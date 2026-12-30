/**
 * Pure integer-cents mirror of backend `PaymentAllocationCalculator`.
 * Provides instant, drift-free allocation & partial-balance redistribution previews.
 */

export type PaymentAllocationStrategy = "PROGRESSIVE" | "REGRESSIVE";
export type RemainingBalanceStrategy =
  | "KEEP_ON_INSTALLMENT"
  | "NEXT_INSTALLMENT"
  | "FINAL_INSTALLMENTS";

export type PaymentScenario =
  | "EMPTY"
  | "INVALID"
  | "FULLY_PAID"
  | "EXCEEDS_TOTAL_OUTSTANDING"
  | "EXACT"
  | "PARTIAL"
  | "EXCEEDS_CURRENT_INSTALLMENT"
  | "FLEXIBLE";

export interface InstallmentAllocationSnapshot {
  id: string;
  installmentNumber: number;
  dueDate: string | null;
  currentAmountCents: number;
  paidAmountCents: number;
}

export interface AllocationPreviewRow {
  installmentId: string;
  installmentNumber: number;
  dueDate: string | null;
  previousAmountCents: number;
  newAmountCents: number;
  previousPaidCents: number;
  allocatedCents: number;
  newPaidCents: number;
  newRemainingCents: number;
  balanceDeltaCents: number;
  isPrimary: boolean;
  resultingStatus: "PAID" | "PARTIALLY_PAID" | "PENDING";
}

export interface PaymentAllocationPreview {
  scenario: PaymentScenario;
  totalSaleCents: number;
  totalPaidBeforeCents: number;
  totalOutstandingBeforeCents: number;
  totalPaidAfterCents: number;
  totalOutstandingAfterCents: number;
  currentInstallmentId: string | null;
  currentInstallmentNumber: number | null;
  currentInstallmentAmountCents: number;
  currentInstallmentRemainingCents: number;
  differenceCents: number;
  requiresAllocationStrategy: boolean;
  canRedistributeRemaining: boolean;
  effectiveAllocationStrategy: PaymentAllocationStrategy | null;
  effectiveRemainingBalanceStrategy: RemainingBalanceStrategy | null;
  rows: AllocationPreviewRow[];
  canSubmit: boolean;
}

function sortChronologically(
  list: InstallmentAllocationSnapshot[]
): InstallmentAllocationSnapshot[] {
  return [...list].sort((a, b) => {
    if (a.dueDate && b.dueDate) {
      const cmp = a.dueDate.localeCompare(b.dueDate);
      if (cmp !== 0) return cmp;
    } else if (a.dueDate && !b.dueDate) {
      return -1;
    } else if (!a.dueDate && b.dueDate) {
      return 1;
    }
    return a.installmentNumber - b.installmentNumber;
  });
}

function deriveStatus(
  amountCents: number,
  paidCents: number
): "PAID" | "PARTIALLY_PAID" | "PENDING" {
  const remaining = Math.max(0, amountCents - paidCents);
  if (remaining === 0) return "PAID";
  if (paidCents > 0) return "PARTIALLY_PAID";
  return "PENDING";
}

export function computePaymentAllocationPreview(params: {
  totalSaleCents: number;
  totalConfirmedPaidCents: number;
  installments: InstallmentAllocationSnapshot[];
  targetInstallmentId: string | null;
  paymentAmountCents: number | null;
  allocationStrategy: PaymentAllocationStrategy | null;
  remainingBalanceStrategy: RemainingBalanceStrategy | null;
}): PaymentAllocationPreview {
  const totalSaleCents = Math.max(0, Math.trunc(params.totalSaleCents));
  const totalPaidBeforeCents = Math.max(0, Math.trunc(params.totalConfirmedPaidCents));
  const reservationOutstanding = Math.max(0, totalSaleCents - totalPaidBeforeCents);

  const ordered = sortChronologically(params.installments);
  const remainingMap = new Map<string, number>();
  let totalInstOutstanding = 0;

  for (const inst of ordered) {
    const rem = Math.max(0, Math.trunc(inst.currentAmountCents) - Math.trunc(inst.paidAmountCents));
    remainingMap.set(inst.id, rem);
    totalInstOutstanding += rem;
  }

  const maxAllowed =
    ordered.length > 0
      ? Math.min(totalInstOutstanding, reservationOutstanding)
      : reservationOutstanding;

  let currentIdx = -1;
  if (ordered.length > 0) {
    if (params.targetInstallmentId) {
      currentIdx = ordered.findIndex((i) => i.id === params.targetInstallmentId);
      if (currentIdx !== -1 && (remainingMap.get(ordered[currentIdx].id) ?? 0) <= 0) {
        currentIdx = ordered.findIndex((i) => (remainingMap.get(i.id) ?? 0) > 0);
      }
    } else {
      currentIdx = ordered.findIndex((i) => (remainingMap.get(i.id) ?? 0) > 0);
    }
  }

  const current = currentIdx >= 0 ? ordered[currentIdx] : null;
  const currentRem = current ? (remainingMap.get(current.id) ?? 0) : maxAllowed;

  const base: PaymentAllocationPreview = {
    scenario: "EMPTY",
    totalSaleCents,
    totalPaidBeforeCents,
    totalOutstandingBeforeCents: maxAllowed,
    totalPaidAfterCents: totalPaidBeforeCents,
    totalOutstandingAfterCents: maxAllowed,
    currentInstallmentId: current?.id ?? null,
    currentInstallmentNumber: current?.installmentNumber ?? null,
    currentInstallmentAmountCents: current?.currentAmountCents ?? totalSaleCents,
    currentInstallmentRemainingCents: currentRem,
    differenceCents: 0,
    requiresAllocationStrategy: false,
    canRedistributeRemaining: false,
    effectiveAllocationStrategy: null,
    effectiveRemainingBalanceStrategy: null,
    rows: [],
    canSubmit: false,
  };

  if (maxAllowed <= 0) {
    return { ...base, scenario: "FULLY_PAID" };
  }

  if (params.paymentAmountCents === null) {
    return { ...base, scenario: "EMPTY" };
  }

  const amount = Math.trunc(params.paymentAmountCents);
  if (!Number.isFinite(amount) || amount <= 0) {
    return { ...base, scenario: "INVALID" };
  }

  if (amount > maxAllowed) {
    return {
      ...base,
      scenario: "EXCEEDS_TOTAL_OUTSTANDING",
      differenceCents: amount - maxAllowed,
      canSubmit: false,
    };
  }

  if (ordered.length === 0 || !current) {
    return {
      ...base,
      scenario: "FLEXIBLE",
      totalPaidAfterCents: totalPaidBeforeCents + amount,
      totalOutstandingAfterCents: maxAllowed - amount,
      canSubmit: true,
    };
  }

  const diff = amount - currentRem;

  if (diff === 0) {
    const newPaid = current.paidAmountCents + amount;
    return {
      ...base,
      scenario: "EXACT",
      totalPaidAfterCents: totalPaidBeforeCents + amount,
      totalOutstandingAfterCents: maxAllowed - amount,
      differenceCents: 0,
      rows: [
        {
          installmentId: current.id,
          installmentNumber: current.installmentNumber,
          dueDate: current.dueDate,
          previousAmountCents: current.currentAmountCents,
          newAmountCents: current.currentAmountCents,
          previousPaidCents: current.paidAmountCents,
          allocatedCents: amount,
          newPaidCents: newPaid,
          newRemainingCents: 0,
          balanceDeltaCents: 0,
          isPrimary: true,
          resultingStatus: deriveStatus(current.currentAmountCents, newPaid),
        },
      ],
      canSubmit: true,
    };
  }

  if (diff > 0) {
    const strategy = params.allocationStrategy;
    const allocatedMap = new Map<string, number>();
    allocatedMap.set(current.id, currentRem);

    if (strategy) {
      let excess = diff;
      const candidates: InstallmentAllocationSnapshot[] = [];
      if (strategy === "PROGRESSIVE") {
        for (let i = currentIdx + 1; i < ordered.length; i++) {
          if ((remainingMap.get(ordered[i].id) ?? 0) > 0) candidates.push(ordered[i]);
        }
        for (let i = 0; i < currentIdx; i++) {
          if ((remainingMap.get(ordered[i].id) ?? 0) > 0) candidates.push(ordered[i]);
        }
      } else {
        for (let i = ordered.length - 1; i >= 0; i--) {
          if (i === currentIdx) continue;
          if ((remainingMap.get(ordered[i].id) ?? 0) > 0) candidates.push(ordered[i]);
        }
      }

      for (const cand of candidates) {
        if (excess <= 0) break;
        const candRem = remainingMap.get(cand.id) ?? 0;
        const take = Math.min(excess, candRem);
        if (take > 0) {
          allocatedMap.set(cand.id, take);
          excess -= take;
        }
      }
    }

    const rows: AllocationPreviewRow[] = [];
    for (const inst of ordered) {
      const alloc = allocatedMap.get(inst.id) ?? 0;
      if (alloc <= 0) continue;
      const newPaid = inst.paidAmountCents + alloc;
      const newRem = Math.max(0, inst.currentAmountCents - newPaid);
      rows.push({
        installmentId: inst.id,
        installmentNumber: inst.installmentNumber,
        dueDate: inst.dueDate,
        previousAmountCents: inst.currentAmountCents,
        newAmountCents: inst.currentAmountCents,
        previousPaidCents: inst.paidAmountCents,
        allocatedCents: alloc,
        newPaidCents: newPaid,
        newRemainingCents: newRem,
        balanceDeltaCents: 0,
        isPrimary: inst.id === current.id,
        resultingStatus: deriveStatus(inst.currentAmountCents, newPaid),
      });
    }

    return {
      ...base,
      scenario: "EXCEEDS_CURRENT_INSTALLMENT",
      totalPaidAfterCents: totalPaidBeforeCents + amount,
      totalOutstandingAfterCents: maxAllowed - amount,
      differenceCents: diff,
      requiresAllocationStrategy: true,
      effectiveAllocationStrategy: strategy,
      rows,
      canSubmit: Boolean(strategy),
    };
  }

  // Partial payment (amount < currentRem)
  const shortfall = Math.abs(diff);
  const subsequentOpen = ordered
    .slice(currentIdx + 1)
    .filter((i) => (remainingMap.get(i.id) ?? 0) > 0);
  const canRedistribute = subsequentOpen.length > 0;
  const effectiveRemaining: RemainingBalanceStrategy =
    canRedistribute && params.remainingBalanceStrategy
      ? params.remainingBalanceStrategy
      : "KEEP_ON_INSTALLMENT";

  const deltaMap = new Map<string, number>();
  if (effectiveRemaining === "NEXT_INSTALLMENT" && canRedistribute) {
    deltaMap.set(current.id, -shortfall);
    deltaMap.set(subsequentOpen[0].id, shortfall);
  } else if (effectiveRemaining === "FINAL_INSTALLMENTS" && canRedistribute) {
    deltaMap.set(current.id, -shortfall);
    const reversed = [...subsequentOpen].reverse();
    const k = reversed.length;
    const baseShare = Math.floor(shortfall / k);
    const remCents = shortfall % k;
    for (let i = 0; i < k; i++) {
      const share = baseShare + (i < remCents ? 1 : 0);
      if (share > 0) {
        deltaMap.set(reversed[i].id, share);
      }
    }
  }

  const rows: AllocationPreviewRow[] = [];
  for (const inst of ordered) {
    const isPrimary = inst.id === current.id;
    const alloc = isPrimary ? amount : 0;
    const delta = deltaMap.get(inst.id) ?? 0;
    if (!isPrimary && delta === 0) continue;
    const newAmt = inst.currentAmountCents + delta;
    const newPaid = inst.paidAmountCents + alloc;
    const newRem = Math.max(0, newAmt - newPaid);
    rows.push({
      installmentId: inst.id,
      installmentNumber: inst.installmentNumber,
      dueDate: inst.dueDate,
      previousAmountCents: inst.currentAmountCents,
      newAmountCents: newAmt,
      previousPaidCents: inst.paidAmountCents,
      allocatedCents: alloc,
      newPaidCents: newPaid,
      newRemainingCents: newRem,
      balanceDeltaCents: delta,
      isPrimary,
      resultingStatus: deriveStatus(newAmt, newPaid),
    });
  }

  return {
    ...base,
    scenario: "PARTIAL",
    totalPaidAfterCents: totalPaidBeforeCents + amount,
    totalOutstandingAfterCents: maxAllowed - amount,
    differenceCents: -shortfall,
    canRedistributeRemaining: canRedistribute,
    effectiveRemainingBalanceStrategy: effectiveRemaining,
    rows,
    canSubmit: true,
  };
}
