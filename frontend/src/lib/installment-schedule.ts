export const MIN_PAYMENT_DAY = 1;
export const MAX_PAYMENT_DAY = 31;

export type InstallmentConfigurationMode = "EQUAL" | "CUSTOM";

export type InstallmentScheduleStatus =
  | "BALANCED"
  | "INCOMPLETE"
  | "EXCEEDING";

export interface PreviewInstallmentItem {
  number: number;
  dueDate: string;
  amount: number;
}

export interface FlexibleInstallmentDraft {
  id?: string | null;
  key: string;
  manualAmount: boolean;
  /** User-entered amount when manualAmount is true (in currency units, e.g. 1000.00). */
  amountInput: string;
  dueDate: string;
  description: string;
  /** Existing confirmed paid amount (when editing an existing reservation). */
  paidAmount?: number;
}

export interface CalculatedFlexibleInstallment {
  id?: string | null;
  key: string;
  installmentNumber: number;
  amount: number;
  manualAmount: boolean;
  dueDate: string;
  description: string;
  paidAmount: number;
  invalidReason?: "NEGATIVE_AMOUNT" | "BELOW_PAID" | "ZERO_AMOUNT";
}

export interface FlexibleScheduleCalculationResult {
  mode: InstallmentConfigurationMode;
  installments: CalculatedFlexibleInstallment[];
  totalSaleAmount: number;
  totalManualAmount: number;
  totalAutomaticAmount: number;
  totalScheduledAmount: number;
  remainingUnscheduledBalance: number;
  differenceFromTotal: number;
  manualCount: number;
  automaticCount: number;
  status: InstallmentScheduleStatus;
  valid: boolean;
  hasNegativeInstallment: boolean;
  hasZeroInstallment: boolean;
  hasNegativeAutomaticDistribution: boolean;
  hasBelowPaidInstallment: boolean;
  allManualMismatch: boolean;
}

export function isValidPaymentDay(day: number): boolean {
  return Number.isInteger(day) && day >= MIN_PAYMENT_DAY && day <= MAX_PAYMENT_DAY;
}

export function clampPaymentDay(day: number): number {
  if (!Number.isFinite(day)) return MIN_PAYMENT_DAY;
  return Math.max(MIN_PAYMENT_DAY, Math.min(MAX_PAYMENT_DAY, Math.trunc(day)));
}

function pad2(value: number): string {
  return String(value).padStart(2, "0");
}

function parseIsoDateParts(
  dateStr: string
): { year: number; month: number; day: number } | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec((dateStr || "").trim());
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  const check = new Date(Date.UTC(year, month - 1, day));
  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() + 1 !== month ||
    check.getUTCDate() !== day
  ) {
    return null;
  }
  return { year, month, day };
}

export function getDaysInMonth(year: number, month1Based: number): number {
  return new Date(Date.UTC(year, month1Based, 0)).getUTCDate();
}

export function resolveDueDateForYearMonth(
  year: number,
  month1Based: number,
  paymentDay: number
): string {
  const safeDay = clampPaymentDay(paymentDay);
  const effectiveDay = Math.min(safeDay, getDaysInMonth(year, month1Based));
  return `${year}-${pad2(month1Based)}-${pad2(effectiveDay)}`;
}

export function wasDueDateAdjustedForShortMonth(
  dueDate: string,
  selectedPaymentDay: number
): boolean {
  if (!isValidPaymentDay(selectedPaymentDay)) return false;
  const parts = parseIsoDateParts(dueDate);
  if (!parts) return false;
  return (
    parts.day < selectedPaymentDay &&
    parts.day === getDaysInMonth(parts.year, parts.month)
  );
}

export function getDefaultFirstDueDate(now: Date = new Date()): string {
  const day = clampPaymentDay(now.getDate());
  return resolveDueDateForYearMonth(now.getFullYear(), now.getMonth() + 1, day);
}

export function extractDayOfMonth(dateStr: string): number | null {
  const parts = parseIsoDateParts(dateStr);
  return parts ? parts.day : null;
}

export function applyPaymentDayToDateString(dateStr: string, paymentDay: number): string {
  const parts = parseIsoDateParts(dateStr);
  if (!parts) return getDefaultFirstDueDate();
  return resolveDueDateForYearMonth(parts.year, parts.month, paymentDay);
}

/**
 * Computes monthly due date matching backend Java LocalDate/YearMonth rules:
 * - offsetMonths === 0 returns firstDueDate directly
 * - offsetMonths >= 1 advances month-by-month using the selected paymentDay (1..31),
 *   clamped to the last valid calendar day of the target month.
 */
export function calculateMonthlyDueDate(
  firstDueDate: string,
  offsetMonths: number,
  paymentDay: number
): string {
  const parts = parseIsoDateParts(firstDueDate);
  if (!parts) return firstDueDate;
  if (offsetMonths <= 0) return firstDueDate;

  const safeDay = clampPaymentDay(paymentDay);
  const zeroBasedMonth = parts.month - 1 + offsetMonths;
  const targetYear = parts.year + Math.floor(zeroBasedMonth / 12);
  const targetMonth = (((zeroBasedMonth % 12) + 12) % 12) + 1;
  return resolveDueDateForYearMonth(targetYear, targetMonth, safeDay);
}

export function generateInstallmentSchedulePreview(
  totalAmount: number,
  installmentCount: number,
  firstDueDate: string,
  paymentDay: number
): PreviewInstallmentItem[] {
  const count = Math.max(1, Math.min(120, Math.trunc(installmentCount || 1)));
  const totalCents = Math.max(0, Math.round((Number(totalAmount) || 0) * 100));
  const baseCents = Math.floor(totalCents / count);
  const remainder = totalCents - baseCents * count;
  const effectiveDay = clampPaymentDay(paymentDay);

  return Array.from({ length: count }).map((_, idx) => {
    const cents = idx < remainder ? baseCents + 1 : baseCents;
    return {
      number: idx + 1,
      dueDate: calculateMonthlyDueDate(firstDueDate, idx, effectiveDay),
      amount: cents / 100,
    };
  });
}

function toCents(value: number): number {
  if (!Number.isFinite(value)) return 0;
  return Math.round(value * 100);
}

function centsToMoney(cents: number): number {
  return Number((cents / 100).toFixed(2));
}

function roundHalfUpDivideCents(numeratorCents: number, count: number): number {
  if (count <= 0) return 0;
  const sign = numeratorCents < 0 ? -1 : 1;
  const abs = Math.abs(numeratorCents);
  const q = Math.floor((abs * 2 + count) / (2 * count));
  return sign * q;
}

function parseAmountInputCents(raw: string): { validNumber: boolean; cents: number } {
  let cleaned = String(raw ?? "")
    .replace(/R\$/gi, "")
    .replace(/[\s\u00A0]/g, "");
  if (!cleaned) {
    return { validNumber: false, cents: 0 };
  }
  const isNeg = cleaned.startsWith("-");
  if (isNeg) cleaned = cleaned.slice(1);
  if (!cleaned) return { validNumber: false, cents: 0 };

  let intDigits = "";
  let fracDigits = "";
  if (cleaned.includes(",")) {
    const commaIdx = cleaned.indexOf(",");
    if (cleaned.indexOf(",", commaIdx + 1) !== -1) return { validNumber: false, cents: 0 };
    const left = cleaned.slice(0, commaIdx).replace(/\./g, "");
    const right = cleaned.slice(commaIdx + 1);
    if (!/^\d*$/.test(left) || !/^\d*$/.test(right)) return { validNumber: false, cents: 0 };
    intDigits = left || "0";
    fracDigits = right.slice(0, 2);
  } else if (cleaned.includes(".")) {
    if (/^\d+\.\d{1,2}$/.test(cleaned)) {
      const [l, r] = cleaned.split(".");
      intDigits = l;
      fracDigits = r;
    } else if (/^\d{1,3}(\.\d{3})+$/.test(cleaned)) {
      intDigits = cleaned.replace(/\./g, "");
      fracDigits = "";
    } else {
      return { validNumber: false, cents: 0 };
    }
  } else {
    if (!/^\d+$/.test(cleaned)) return { validNumber: false, cents: 0 };
    intDigits = cleaned;
  }

  const paddedFrac = (fracDigits + "00").slice(0, 2);
  const cents = Number.parseInt(intDigits, 10) * 100 + Number.parseInt(paddedFrac, 10);
  if (!Number.isSafeInteger(cents)) return { validNumber: false, cents: 0 };
  return { validNumber: true, cents: isNeg ? -cents : cents };
}

/**
 * Resize a draft list to `targetCount` while preserving every existing manual/automatic row
 * (amounts, manual flags, due dates, descriptions, IDs). New rows default to automatic.
 */
export function resizeFlexibleInstallmentDrafts(
  current: FlexibleInstallmentDraft[],
  targetCount: number,
  firstDueDate: string,
  paymentDay: number
): FlexibleInstallmentDraft[] {
  const count = Math.max(1, Math.min(120, Math.trunc(targetCount || 1)));
  if (current.length === count) {
    return current;
  }
  if (current.length > count) {
    // Prefer trimming from the end, keeping rows with payments intact if possible
    const kept = current.slice(0, count);
    return kept;
  }
  const next = [...current];
  const safeDay = clampPaymentDay(paymentDay);
  for (let i = current.length; i < count; i++) {
    const autoDate = firstDueDate ? calculateMonthlyDueDate(firstDueDate, i, safeDay) : "";
    next.push({
      id: null,
      key: `inst-${i + 1}-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
      manualAmount: false,
      amountInput: "",
      dueDate: autoDate,
      description: "",
      paidAmount: 0,
    });
  }
  return next;
}

/**
 * Produces identical financial distribution and validation results as backend
 * `InstallmentCalculationService.generateSchedule` and `generateCustomSchedule`.
 *
 * Never mutates `amountInput` of manually configured rows.
 */
export function calculateFlexibleInstallmentSchedule(params: {
  mode: InstallmentConfigurationMode;
  totalAmount: number;
  installmentCount: number;
  drafts: FlexibleInstallmentDraft[];
  firstDueDate?: string;
  paymentDay?: number;
  /** When true, EQUAL mode assigns any rounding difference to the FINAL installment. */
  finalInstallmentRounding?: boolean;
}): FlexibleScheduleCalculationResult {
  const {
    mode,
    totalAmount,
    installmentCount,
    drafts,
    firstDueDate = "",
    paymentDay = 15,
    finalInstallmentRounding = false,
  } = params;

  const totalCents = Math.max(0, toCents(Number(totalAmount) || 0));
  const safeDay = clampPaymentDay(paymentDay);

  if (mode === "EQUAL") {
    const count = Math.max(1, Math.min(120, Math.trunc(installmentCount || drafts.length || 1)));
    let baseCents = Math.floor(totalCents / count);
    let remainderCents = totalCents - baseCents * count;
    let lastCents = baseCents;

    if (finalInstallmentRounding && totalCents > 0) {
      let roundedBase = roundHalfUpDivideCents(totalCents, count);
      let roundedLast = totalCents - roundedBase * (count - 1);
      if (roundedBase <= 0 || roundedLast <= 0) {
        const floorBase = Math.floor(totalCents / count);
        roundedBase = floorBase;
        roundedLast = totalCents - floorBase * (count - 1);
      }
      baseCents = roundedBase;
      lastCents = roundedLast;
      remainderCents = 0;
    }

    let hasZeroInstallment = false;
    let hasBelowPaidInstallment = false;

    const installments: CalculatedFlexibleInstallment[] = Array.from({ length: count }).map(
      (_, idx) => {
        const cents =
          totalCents === 0
            ? 0
            : finalInstallmentRounding
              ? idx === count - 1
                ? lastCents
                : baseCents
              : baseCents + (idx < remainderCents ? 1 : 0);
        const existing = drafts[idx];
        const paidCents = toCents(existing?.paidAmount ?? 0);
        const dueDate =
          firstDueDate
            ? calculateMonthlyDueDate(firstDueDate, idx, safeDay)
            : (existing?.dueDate || "");
        let invalidReason: CalculatedFlexibleInstallment["invalidReason"];
        if (totalCents > 0 && cents <= 0) {
          hasZeroInstallment = true;
          invalidReason = "ZERO_AMOUNT";
        } else if (paidCents > cents) {
          hasBelowPaidInstallment = true;
          invalidReason = "BELOW_PAID";
        }
        return {
          id: existing?.id ?? null,
          key: existing?.key ?? `eq-${idx + 1}`,
          installmentNumber: idx + 1,
          amount: centsToMoney(cents),
          manualAmount: false,
          dueDate,
          description: existing?.description ?? "",
          paidAmount: centsToMoney(paidCents),
          invalidReason,
        };
      }
    );

    const scheduledCents = installments.reduce((acc, it) => acc + toCents(it.amount), 0);
    const remainingCents = totalCents - scheduledCents;
    const diffCents = scheduledCents - totalCents;
    const valid =
      totalCents > 0 &&
      remainingCents === 0 &&
      !hasZeroInstallment &&
      !hasBelowPaidInstallment &&
      !(totalCents < count);

    return {
      mode: "EQUAL",
      installments,
      totalSaleAmount: centsToMoney(totalCents),
      totalManualAmount: 0,
      totalAutomaticAmount: centsToMoney(scheduledCents),
      totalScheduledAmount: centsToMoney(scheduledCents),
      remainingUnscheduledBalance: centsToMoney(remainingCents),
      differenceFromTotal: centsToMoney(diffCents),
      manualCount: 0,
      automaticCount: count,
      status:
        diffCents === 0 ? "BALANCED" : diffCents > 0 ? "EXCEEDING" : "INCOMPLETE",
      valid,
      hasNegativeInstallment: false,
      hasZeroInstallment,
      hasNegativeAutomaticDistribution: false,
      hasBelowPaidInstallment,
      allManualMismatch: false,
    };
  }

  // CUSTOM MODE
  const effectiveDrafts =
    drafts.length > 0
      ? drafts
      : resizeFlexibleInstallmentDrafts([], installmentCount || 1, firstDueDate, safeDay);
  const n = effectiveDrafts.length;

  let manualCentsSum = 0;
  const autoIndices: number[] = [];
  const manualCentsByIdx: number[] = new Array(n).fill(0);
  let hasNegativeInstallment = false;
  let hasZeroInstallment = false;
  let hasBelowPaidInstallment = false;

  for (let i = 0; i < n; i++) {
    const d = effectiveDrafts[i];
    if (d.manualAmount) {
      const parsed = parseAmountInputCents(d.amountInput);
      const c = parsed.validNumber ? parsed.cents : 0;
      manualCentsByIdx[i] = c;
      if (c < 0) {
        hasNegativeInstallment = true;
      } else if (!parsed.validNumber || (totalCents > 0 && c === 0)) {
        hasZeroInstallment = true;
      }
      if (c > 0) {
        manualCentsSum += c;
      } else if (c < 0) {
        manualCentsSum += c;
      }
    } else {
      autoIndices.push(i);
    }
  }

  const remainingBeforeAutoCents = totalCents - manualCentsSum;
  const autoCentsByIdx: number[] = new Array(n).fill(0);
  let hasNegativeAutomaticDistribution = false;

  if (remainingBeforeAutoCents < 0) {
    hasNegativeAutomaticDistribution = autoIndices.length > 0;
  } else if (autoIndices.length > 0) {
    const autoCount = autoIndices.length;
    if (totalCents === 0) {
      if (n > 1) {
        hasZeroInstallment = true;
      }
    } else if (remainingBeforeAutoCents < autoCount) {
      hasZeroInstallment = true;
      // Distribute best-effort non-negative preview while flagging invalid
      for (let idx = 0; idx < autoCount; idx++) {
        const targetPos = autoIndices[idx];
        autoCentsByIdx[targetPos] = idx < remainingBeforeAutoCents ? 1 : 0;
      }
    } else {
      let baseCents = roundHalfUpDivideCents(remainingBeforeAutoCents, autoCount);
      let lastAutoCents = remainingBeforeAutoCents - baseCents * (autoCount - 1);
      if (baseCents <= 0 || lastAutoCents <= 0) {
        const floorBase = Math.floor(remainingBeforeAutoCents / autoCount);
        baseCents = floorBase;
        lastAutoCents = remainingBeforeAutoCents - floorBase * (autoCount - 1);
      }
      for (let idx = 0; idx < autoCount; idx++) {
        const targetPos = autoIndices[idx];
        autoCentsByIdx[targetPos] = idx === autoCount - 1 ? lastAutoCents : baseCents;
      }
    }
  }

  let autoCentsSum = 0;
  const installments: CalculatedFlexibleInstallment[] = effectiveDrafts.map((d, idx) => {
    const cents = d.manualAmount ? manualCentsByIdx[idx] : autoCentsByIdx[idx];
    if (!d.manualAmount) {
      autoCentsSum += cents;
    }
    const paidCents = toCents(d.paidAmount ?? 0);
    const dueDate =
      d.dueDate || (firstDueDate ? calculateMonthlyDueDate(firstDueDate, idx, safeDay) : "");

    let invalidReason: CalculatedFlexibleInstallment["invalidReason"];
    if (cents < 0) {
      invalidReason = "NEGATIVE_AMOUNT";
    } else if (totalCents > 0 && cents === 0) {
      invalidReason = "ZERO_AMOUNT";
    } else if (paidCents > cents) {
      hasBelowPaidInstallment = true;
      invalidReason = "BELOW_PAID";
    }

    return {
      id: d.id ?? null,
      key: d.key,
      installmentNumber: idx + 1,
      amount: centsToMoney(cents),
      manualAmount: d.manualAmount,
      dueDate,
      description: d.description ?? "",
      paidAmount: centsToMoney(paidCents),
      invalidReason,
    };
  });

  const scheduledCents = manualCentsSum + autoCentsSum;
  const remainingUnscheduledCents = totalCents - scheduledCents;
  const diffCents = scheduledCents - totalCents;
  const allManualMismatch = autoIndices.length === 0 && remainingBeforeAutoCents !== 0;

  let status: InstallmentScheduleStatus = "BALANCED";
  if (diffCents > 0 || remainingBeforeAutoCents < 0) {
    status = "EXCEEDING";
  } else if (diffCents < 0) {
    status = "INCOMPLETE";
  }

  const valid =
    totalCents > 0 &&
    n >= 1 &&
    n <= 120 &&
    remainingBeforeAutoCents >= 0 &&
    diffCents === 0 &&
    !hasNegativeInstallment &&
    !hasZeroInstallment &&
    !hasNegativeAutomaticDistribution &&
    !hasBelowPaidInstallment &&
    !allManualMismatch;

  return {
    mode: "CUSTOM",
    installments,
    totalSaleAmount: centsToMoney(totalCents),
    totalManualAmount: centsToMoney(manualCentsSum),
    totalAutomaticAmount: centsToMoney(autoCentsSum),
    totalScheduledAmount: centsToMoney(scheduledCents),
    remainingUnscheduledBalance: centsToMoney(remainingUnscheduledCents),
    differenceFromTotal: centsToMoney(diffCents),
    manualCount: n - autoIndices.length,
    automaticCount: autoIndices.length,
    status,
    valid,
    hasNegativeInstallment,
    hasZeroInstallment,
    hasNegativeAutomaticDistribution,
    hasBelowPaidInstallment,
    allManualMismatch,
  };
}

export interface InstallmentSubmissionPayload {
  installmentCount: number | null;
  firstDueDate: string | null;
  paymentDay: number | null;
  installmentConfigurationMode: InstallmentConfigurationMode | null;
  installments: Array<{
    amount: number | null;
    manualAmount: boolean;
    dueDate: string | null;
    description: string | null;
  }> | null;
}

export function buildInstallmentSubmissionPayload(params: {
  splitInstallments: boolean;
  mode: InstallmentConfigurationMode;
  installmentCount: number;
  firstDueDate: string;
  paymentDay: number;
  calculatedInstallments: CalculatedFlexibleInstallment[];
}): InstallmentSubmissionPayload {
  if (!params.splitInstallments) {
    return {
      installmentCount: null,
      firstDueDate: null,
      paymentDay: null,
      installmentConfigurationMode: null,
      installments: null,
    };
  }

  const count =
    params.mode === "EQUAL"
      ? params.installmentCount
      : params.calculatedInstallments.length;

  const validDay = isValidPaymentDay(params.paymentDay)
    ? params.paymentDay
    : null;

  return {
    installmentCount: count,
    firstDueDate: params.firstDueDate ? params.firstDueDate : null,
    paymentDay: validDay,
    installmentConfigurationMode: params.mode,
    installments:
      params.mode === "CUSTOM"
        ? params.calculatedInstallments.map((inst) => ({
            amount: inst.manualAmount ? Number(inst.amount.toFixed(2)) : null,
            manualAmount: inst.manualAmount,
            dueDate: inst.dueDate || null,
            description: inst.description.trim() || null,
          }))
        : null,
  };
}

export interface HistoricalInstallmentItem {
  id: string;
  installmentNumber: number;
  originalAmount: number;
  currentAmount: number;
  paidAmount: number;
  outstandingBalance: number;
  dueDate: string | null;
  description: string;
  manualAmount: boolean;
  kind: "FULLY_PAID" | "PARTIALLY_PAID";
}

export interface ReconfigurationPartition {
  totalSaleAmount: number;
  totalRecordedPayments: number;
  totalOutstandingBalance: number;
  fullyPaidInstallments: HistoricalInstallmentItem[];
  partiallyPaidInstallments: HistoricalInstallmentItem[];
  preservedHistoricalInstallments: HistoricalInstallmentItem[];
  unpaidDrafts: FlexibleInstallmentDraft[];
  hasPreservedPayments: boolean;
}

export interface ReconfigurationPreviewResult {
  totalSaleAmount: number;
  totalRecordedPayments: number;
  outstandingBalance: number;
  additionalDownPaymentAmount: number;
  effectiveRemainingBalance: number;
  isFullyPaidWithDownPayment: boolean;
  downPaymentError?: "NEGATIVE_DOWN_PAYMENT" | "EXCEEDS_REMAINING_BALANCE";
  preservedRows: Array<
    HistoricalInstallmentItem & {
      finalInstallmentNumber: number;
      finalAmount: number;
      redistributedBalance: number;
      readOnly: true;
    }
  >;
  newOutstandingCalculation: FlexibleScheduleCalculationResult;
  totalInstallmentsAfter: number;
  valid: boolean;
}

export function partitionInstallmentsForReconfiguration(params: {
  totalSaleAmount: number;
  totalRecordedPayments: number;
  installments: Array<{
    id: string;
    installmentNumber: number;
    amount: number;
    originalAmount?: number | null;
    paidAmount?: number | null;
    outstandingBalance?: number | null;
    dueDate?: string | null;
    description?: string | null;
    manualAmount?: boolean;
  }>;
  fallbackFirstDueDate?: string;
  paymentDay?: number;
}): ReconfigurationPartition {
  const saleCents = Math.max(0, toCents(Number(params.totalSaleAmount) || 0));
  const paidTotalCents = Math.max(0, toCents(Number(params.totalRecordedPayments) || 0));
  const outstandingTotalCents = Math.max(0, saleCents - paidTotalCents);

  const sorted = [...(params.installments ?? [])].sort(
    (a, b) => a.installmentNumber - b.installmentNumber
  );

  const fullyPaidInstallments: HistoricalInstallmentItem[] = [];
  const partiallyPaidInstallments: HistoricalInstallmentItem[] = [];
  const preservedHistoricalInstallments: HistoricalInstallmentItem[] = [];
  const unpaidDrafts: FlexibleInstallmentDraft[] = [];

  for (const inst of sorted) {
    const currentCents = Math.max(0, toCents(Number(inst.amount) || 0));
    const originalCents =
      inst.originalAmount != null
        ? Math.max(0, toCents(Number(inst.originalAmount) || 0))
        : currentCents;
    const paidCents = Math.max(0, toCents(Number(inst.paidAmount ?? 0) || 0));
    const remainingCents = Math.max(0, currentCents - paidCents);

    if (paidCents > 0) {
      const kind: "FULLY_PAID" | "PARTIALLY_PAID" =
        remainingCents === 0 ? "FULLY_PAID" : "PARTIALLY_PAID";
      const item: HistoricalInstallmentItem = {
        id: inst.id,
        installmentNumber: inst.installmentNumber,
        originalAmount: centsToMoney(originalCents),
        currentAmount: centsToMoney(currentCents),
        paidAmount: centsToMoney(paidCents),
        outstandingBalance: centsToMoney(remainingCents),
        dueDate: inst.dueDate ?? null,
        description: inst.description ?? "",
        manualAmount: Boolean(inst.manualAmount),
        kind,
      };
      preservedHistoricalInstallments.push(item);
      if (kind === "FULLY_PAID") {
        fullyPaidInstallments.push(item);
      } else {
        partiallyPaidInstallments.push(item);
      }
    } else {
      unpaidDrafts.push({
        id: inst.id,
        key: inst.id,
        manualAmount: Boolean(inst.manualAmount),
        amountInput: inst.manualAmount ? centsToMoney(currentCents).toFixed(2) : "",
        dueDate: inst.dueDate ?? "",
        description: inst.description ?? "",
        paidAmount: 0,
      });
    }
  }

  if (unpaidDrafts.length === 0 && outstandingTotalCents > 0) {
    unpaidDrafts.push({
      id: null,
      key: `new-outstanding-1`,
      manualAmount: false,
      amountInput: "",
      dueDate: params.fallbackFirstDueDate ?? "",
      description: "",
      paidAmount: 0,
    });
  }

  return {
    totalSaleAmount: centsToMoney(saleCents),
    totalRecordedPayments: centsToMoney(paidTotalCents),
    totalOutstandingBalance: centsToMoney(outstandingTotalCents),
    fullyPaidInstallments,
    partiallyPaidInstallments,
    preservedHistoricalInstallments,
    unpaidDrafts,
    hasPreservedPayments:
      preservedHistoricalInstallments.length > 0 || paidTotalCents > 0,
  };
}

export function buildReconfigurationSchedulePreview(params: {
  totalSaleAmount: number;
  totalRecordedPayments: number;
  preservedInstallments: HistoricalInstallmentItem[];
  mode: InstallmentConfigurationMode;
  installmentCount: number;
  drafts: FlexibleInstallmentDraft[];
  firstDueDate?: string;
  paymentDay?: number;
  additionalDownPaymentAmount?: number;
}): ReconfigurationPreviewResult {
  const saleCents = Math.max(0, toCents(Number(params.totalSaleAmount) || 0));
  const paidTotalCents = Math.max(0, toCents(Number(params.totalRecordedPayments) || 0));
  const outstandingCents = Math.max(0, saleCents - paidTotalCents);
  const outstandingBalance = centsToMoney(outstandingCents);

  const rawAdditionalDp = Number(params.additionalDownPaymentAmount ?? 0);
  const additionalDpCents = Number.isFinite(rawAdditionalDp) ? toCents(rawAdditionalDp) : 0;
  let downPaymentError: ReconfigurationPreviewResult["downPaymentError"];
  if (additionalDpCents < 0) {
    downPaymentError = "NEGATIVE_DOWN_PAYMENT";
  } else if (additionalDpCents > outstandingCents) {
    downPaymentError = "EXCEEDS_REMAINING_BALANCE";
  }
  const safeAdditionalDpCents = downPaymentError ? 0 : Math.max(0, additionalDpCents);
  const effectiveRemainingCents = Math.max(0, outstandingCents - safeAdditionalDpCents);
  const effectiveRemainingBalance = centsToMoney(effectiveRemainingCents);
  const isFullyPaidWithDownPayment =
    !downPaymentError && safeAdditionalDpCents > 0 && effectiveRemainingCents === 0;

  const preservedRows = params.preservedInstallments.map((item, idx) => ({
    ...item,
    finalInstallmentNumber: idx + 1,
    finalAmount:
      item.kind === "FULLY_PAID" ? item.currentAmount : item.paidAmount,
    redistributedBalance:
      item.kind === "FULLY_PAID" ? 0 : item.outstandingBalance,
    readOnly: true as const,
  }));

  // Guarantee drafts passed to calculation never carry historical paid amounts
  const cleanUnpaidDrafts = params.drafts.map((d) => ({
    ...d,
    paidAmount: 0,
  }));

  const newOutstandingCalculation = isFullyPaidWithDownPayment
    ? {
        mode: params.mode,
        installments: [],
        totalSaleAmount: 0,
        totalManualAmount: 0,
        totalAutomaticAmount: 0,
        totalScheduledAmount: 0,
        remainingUnscheduledBalance: 0,
        differenceFromTotal: 0,
        manualCount: 0,
        automaticCount: 0,
        status: "BALANCED" as const,
        valid: true,
        hasNegativeInstallment: false,
        hasZeroInstallment: false,
        hasNegativeAutomaticDistribution: false,
        hasBelowPaidInstallment: false,
        allManualMismatch: false,
      }
    : calculateFlexibleInstallmentSchedule({
        mode: params.mode,
        totalAmount: effectiveRemainingBalance,
        installmentCount:
          params.mode === "EQUAL"
            ? params.installmentCount
            : cleanUnpaidDrafts.length || params.installmentCount,
        drafts: cleanUnpaidDrafts,
        firstDueDate: params.firstDueDate,
        paymentDay: params.paymentDay,
        finalInstallmentRounding: true,
      });

  return {
    totalSaleAmount: centsToMoney(saleCents),
    totalRecordedPayments: centsToMoney(paidTotalCents),
    outstandingBalance,
    additionalDownPaymentAmount: centsToMoney(Math.max(0, additionalDpCents)),
    effectiveRemainingBalance,
    isFullyPaidWithDownPayment,
    downPaymentError,
    preservedRows,
    newOutstandingCalculation,
    totalInstallmentsAfter:
      preservedRows.length + newOutstandingCalculation.installments.length,
    valid:
      !downPaymentError &&
      (isFullyPaidWithDownPayment ||
        (effectiveRemainingCents > 0 && newOutstandingCalculation.valid)),
  };
}

export interface ReconfigurationSubmissionPayload {
  mode: InstallmentConfigurationMode;
  installmentCount: number | null;
  firstDueDate: string | null;
  paymentDay: number | null;
  installments: Array<{
    id: string | null;
    amount: number | null;
    manualAmount: boolean;
    dueDate: string | null;
    description: string | null;
  }>;
  downPaymentAmount?: number | null;
  downPaymentMethod?: string | null;
  downPaymentDate?: string | null;
}

export function buildReconfigurationSubmissionPayload(params: {
  mode: InstallmentConfigurationMode;
  firstDueDate: string;
  paymentDay: number;
  preservedInstallmentIds: string[];
  newOutstandingInstallments: CalculatedFlexibleInstallment[];
  downPaymentAmount?: number | null;
  downPaymentMethod?: string | null;
  downPaymentDate?: string | null;
  isFullyPaidWithDownPayment?: boolean;
}): ReconfigurationSubmissionPayload {
  const preservedSet = new Set(params.preservedInstallmentIds);
  const filteredNew = params.isFullyPaidWithDownPayment
    ? []
    : params.newOutstandingInstallments.filter(
        (inst) => !inst.id || !preservedSet.has(inst.id)
      );
  const validDay = isValidPaymentDay(params.paymentDay)
    ? params.paymentDay
    : null;

  const dpCents = toCents(Number(params.downPaymentAmount ?? 0) || 0);
  const hasDp = dpCents > 0;

  return {
    mode: params.mode,
    installmentCount: params.isFullyPaidWithDownPayment ? null : filteredNew.length,
    firstDueDate: params.isFullyPaidWithDownPayment
      ? null
      : params.firstDueDate
        ? params.firstDueDate
        : null,
    paymentDay: params.isFullyPaidWithDownPayment ? null : validDay,
    installments: filteredNew.map((inst) => ({
      id: inst.id ?? null,
      amount:
        params.mode === "CUSTOM" && inst.manualAmount
          ? Number(inst.amount.toFixed(2))
          : null,
      manualAmount: params.mode === "CUSTOM" ? inst.manualAmount : false,
      dueDate:
        params.mode === "EQUAL" && params.firstDueDate
          ? null
          : inst.dueDate || null,
      description: inst.description.trim() || null,
    })),
    ...(hasDp
      ? {
          downPaymentAmount: centsToMoney(dpCents),
          downPaymentMethod: params.downPaymentMethod || null,
          downPaymentDate: params.downPaymentDate || null,
        }
      : {}),
  };
}

export type DownPaymentValidationError =
  | "NEGATIVE_DOWN_PAYMENT"
  | "EXCEEDS_SALE_TOTAL"
  | "MISSING_PAYMENT_METHOD";

export interface DownPaymentSummaryResult {
  totalSaleAmount: number;
  downPaymentAmount: number;
  remainingBalance: number;
  hasDownPayment: boolean;
  isFullyPaidUpfront: boolean;
  valid: boolean;
  error?: DownPaymentValidationError;
}

export function calculateDownPaymentSummary(params: {
  totalSaleAmount: number;
  downPaymentAmount: number;
  downPaymentMethod?: string | null;
}): DownPaymentSummaryResult {
  const saleCents = Math.max(0, toCents(Number(params.totalSaleAmount) || 0));
  const rawDp = Number(params.downPaymentAmount ?? 0);
  const dpCents = Number.isFinite(rawDp) ? toCents(rawDp) : 0;

  let error: DownPaymentValidationError | undefined;
  if (dpCents < 0) {
    error = "NEGATIVE_DOWN_PAYMENT";
  } else if (dpCents > saleCents) {
    error = "EXCEEDS_SALE_TOTAL";
  } else if (dpCents > 0 && !params.downPaymentMethod) {
    error = "MISSING_PAYMENT_METHOD";
  }

  const validDpCents = error ? Math.max(0, dpCents) : dpCents;
  const remainingCents = Math.max(0, saleCents - Math.min(saleCents, Math.max(0, dpCents)));
  const hasDownPayment = dpCents > 0;
  const isFullyPaidUpfront =
    !error && saleCents > 0 && dpCents === saleCents && remainingCents === 0;

  return {
    totalSaleAmount: centsToMoney(saleCents),
    downPaymentAmount: centsToMoney(validDpCents),
    remainingBalance: centsToMoney(remainingCents),
    hasDownPayment,
    isFullyPaidUpfront,
    valid: !error,
    error,
  };
}

export interface SalePaymentSubmissionPayload extends InstallmentSubmissionPayload {
  downPaymentAmount: number | null;
  downPaymentMethod: string | null;
  downPaymentDate: string | null;
  clientRequestId: string | null;
}

export function buildSalePaymentSubmissionPayload(params: {
  totalSaleAmount: number;
  downPaymentAmount: number;
  downPaymentMethod: string;
  downPaymentDate: string;
  clientRequestId?: string | null;
  splitInstallments: boolean;
  mode: InstallmentConfigurationMode;
  installmentCount: number;
  firstDueDate: string;
  paymentDay: number;
  calculatedInstallments: CalculatedFlexibleInstallment[];
}): SalePaymentSubmissionPayload {
  const dpSummary = calculateDownPaymentSummary({
    totalSaleAmount: params.totalSaleAmount,
    downPaymentAmount: params.downPaymentAmount,
    downPaymentMethod: params.downPaymentMethod,
  });

  const shouldSplit = params.splitInstallments && !dpSummary.isFullyPaidUpfront && dpSummary.remainingBalance > 0;
  const installmentPayload = buildInstallmentSubmissionPayload({
    splitInstallments: shouldSplit,
    mode: params.mode,
    installmentCount: params.installmentCount,
    firstDueDate: params.firstDueDate,
    paymentDay: params.paymentDay,
    calculatedInstallments: params.calculatedInstallments,
  });

  return {
    ...installmentPayload,
    downPaymentAmount: dpSummary.hasDownPayment ? dpSummary.downPaymentAmount : null,
    downPaymentMethod: dpSummary.hasDownPayment ? params.downPaymentMethod || null : null,
    downPaymentDate: dpSummary.hasDownPayment ? params.downPaymentDate || null : null,
    clientRequestId: params.clientRequestId ? params.clientRequestId : null,
  };
}
