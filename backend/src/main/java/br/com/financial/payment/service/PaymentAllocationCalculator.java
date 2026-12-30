package br.com.financial.payment.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure deterministic payment allocation and partial-balance redistribution engine.
 *
 * <p>All monetary math uses {@link BigDecimal} at scale 2 ({@link RoundingMode#HALF_UP}) or exact
 * integer cents to guarantee zero floating-point drift and strict preservation of: {@code Total
 * Sale Amount = Total Recorded Payments + Total Outstanding Balance}.
 */
public final class PaymentAllocationCalculator {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private static final Comparator<InstallmentSnapshot> CHRONOLOGICAL_ORDER =
      Comparator.comparing(
              InstallmentSnapshot::dueDate, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparingInt(InstallmentSnapshot::installmentNumber);

  public record InstallmentSnapshot(
      UUID id,
      int installmentNumber,
      LocalDate dueDate,
      BigDecimal currentAmount,
      BigDecimal confirmedPaidAmount) {}

  public record AllocationLine(
      UUID installmentId, int installmentNumber, BigDecimal allocatedAmount, int allocationOrder) {}

  public record BalanceRedistributionLine(
      UUID sourceInstallmentId,
      UUID targetInstallmentId,
      BigDecimal amount,
      RemainingBalanceStrategy strategy) {}

  public record AllocationPlan(
      UUID primaryInstallmentId,
      PaymentAllocationStrategy effectiveAllocationStrategy,
      RemainingBalanceStrategy effectiveRemainingBalanceStrategy,
      List<AllocationLine> allocations,
      List<BalanceRedistributionLine> balanceAdjustments,
      Map<UUID, BigDecimal> updatedInstallmentAmounts) {}

  private PaymentAllocationCalculator() {}

  public static AllocationPlan calculate(
      BigDecimal totalSaleAmount,
      BigDecimal totalConfirmedPaid,
      List<InstallmentSnapshot> rawInstallments,
      UUID targetInstallmentId,
      BigDecimal rawPaymentAmount,
      PaymentAllocationStrategy allocationStrategy,
      RemainingBalanceStrategy remainingBalanceStrategy) {
    if (rawPaymentAmount == null) {
      throw new BadRequestException("Payment amount is required");
    }
    BigDecimal paymentAmount = normalize(rawPaymentAmount);
    if (paymentAmount.compareTo(ZERO) <= 0) {
      throw new BadRequestException("Payment amount must be greater than zero");
    }

    BigDecimal saleTotal = normalize(totalSaleAmount);
    BigDecimal alreadyPaid = normalize(totalConfirmedPaid);
    BigDecimal reservationOutstanding = saleTotal.subtract(alreadyPaid).max(ZERO);

    if (rawInstallments == null || rawInstallments.isEmpty()) {
      if (reservationOutstanding.compareTo(ZERO) <= 0) {
        throw new ConflictException("Sale is already fully paid");
      }
      if (paymentAmount.compareTo(reservationOutstanding) > 0) {
        throw new ConflictException(
            "Payment amount ("
                + paymentAmount
                + ") exceeds total outstanding balance ("
                + reservationOutstanding
                + ")");
      }
      return new AllocationPlan(null, null, null, List.of(), List.of(), Map.of());
    }

    List<InstallmentSnapshot> ordered =
        rawInstallments.stream()
            .map(
                s ->
                    new InstallmentSnapshot(
                        s.id(),
                        s.installmentNumber(),
                        s.dueDate(),
                        normalize(s.currentAmount()),
                        normalize(s.confirmedPaidAmount())))
            .sorted(CHRONOLOGICAL_ORDER)
            .toList();

    Map<UUID, BigDecimal> remainingById = new LinkedHashMap<>();
    BigDecimal totalInstallmentOutstanding = ZERO;
    BigDecimal totalScheduledBefore = ZERO;
    for (InstallmentSnapshot snap : ordered) {
      BigDecimal remaining = snap.currentAmount().subtract(snap.confirmedPaidAmount());
      if (remaining.compareTo(ZERO) < 0) {
        throw new ConflictException(
            "Installment #" + snap.installmentNumber() + " has a negative remaining balance");
      }
      remainingById.put(snap.id(), remaining);
      totalInstallmentOutstanding = totalInstallmentOutstanding.add(remaining);
      totalScheduledBefore = totalScheduledBefore.add(snap.currentAmount());
    }

    BigDecimal maxAllowed = totalInstallmentOutstanding.min(reservationOutstanding);
    if (maxAllowed.compareTo(ZERO) <= 0) {
      throw new ConflictException("Sale is already fully paid");
    }
    if (paymentAmount.compareTo(maxAllowed) > 0) {
      throw new ConflictException(
          "Payment amount ("
              + paymentAmount
              + ") exceeds total outstanding balance ("
              + maxAllowed
              + ")");
    }

    int currentIdx = resolveCurrentInstallmentIndex(ordered, remainingById, targetInstallmentId);
    InstallmentSnapshot current = ordered.get(currentIdx);
    BigDecimal currentRemaining = remainingById.get(current.id());

    List<AllocationLine> allocations = new ArrayList<>();
    List<BalanceRedistributionLine> adjustments = new ArrayList<>();
    Map<UUID, BigDecimal> updatedAmounts = new LinkedHashMap<>();
    PaymentAllocationStrategy effectiveAllocation = null;
    RemainingBalanceStrategy effectiveRemaining = null;

    int cmp = paymentAmount.compareTo(currentRemaining);
    if (cmp == 0) {
      // Exact payment on current installment
      allocations.add(new AllocationLine(current.id(), current.installmentNumber(), paymentAmount, 1));
    } else if (cmp > 0) {
      // Exceeds current installment balance -> explicit strategy required
      if (allocationStrategy == null) {
        throw new BadRequestException(
            "Allocation strategy (PROGRESSIVE or REGRESSIVE) is required when payment exceeds the current installment balance");
      }
      effectiveAllocation = allocationStrategy;
      int order = 1;
      allocations.add(
          new AllocationLine(current.id(), current.installmentNumber(), currentRemaining, order++));
      BigDecimal excess = paymentAmount.subtract(currentRemaining);

      List<InstallmentSnapshot> candidates =
          buildExcessCandidates(ordered, remainingById, currentIdx, allocationStrategy);

      for (InstallmentSnapshot candidate : candidates) {
        if (excess.compareTo(ZERO) <= 0) {
          break;
        }
        BigDecimal candidateRemaining = remainingById.get(candidate.id());
        if (candidateRemaining.compareTo(ZERO) <= 0) {
          continue;
        }
        BigDecimal take = excess.min(candidateRemaining);
        allocations.add(
            new AllocationLine(candidate.id(), candidate.installmentNumber(), take, order++));
        excess = excess.subtract(take);
      }

      if (excess.compareTo(ZERO) > 0) {
        throw new ConflictException(
            "Payment amount exceeds allocatable installment balance by " + excess);
      }
    } else {
      // Partial payment on current installment
      allocations.add(new AllocationLine(current.id(), current.installmentNumber(), paymentAmount, 1));
      BigDecimal shortfall = currentRemaining.subtract(paymentAmount);
      effectiveRemaining =
          remainingBalanceStrategy != null
              ? remainingBalanceStrategy
              : RemainingBalanceStrategy.KEEP_ON_INSTALLMENT;

      if (effectiveRemaining != RemainingBalanceStrategy.KEEP_ON_INSTALLMENT) {
        List<InstallmentSnapshot> subsequentOpen = new ArrayList<>();
        for (int i = currentIdx + 1; i < ordered.size(); i++) {
          InstallmentSnapshot candidate = ordered.get(i);
          if (remainingById.get(candidate.id()).compareTo(ZERO) > 0) {
            subsequentOpen.add(candidate);
          }
        }
        if (subsequentOpen.isEmpty()) {
          throw new BadRequestException(
              "No subsequent open installments available to redistribute remaining balance");
        }

        // Current installment becomes settled at what has actually been paid
        BigDecimal settledCurrentAmount = current.currentAmount().subtract(shortfall);
        updatedAmounts.put(current.id(), settledCurrentAmount);

        if (effectiveRemaining == RemainingBalanceStrategy.NEXT_INSTALLMENT) {
          InstallmentSnapshot target = subsequentOpen.getFirst();
          updatedAmounts.put(target.id(), target.currentAmount().add(shortfall));
          adjustments.add(
              new BalanceRedistributionLine(
                  current.id(), target.id(), shortfall, RemainingBalanceStrategy.NEXT_INSTALLMENT));
        } else {
          // FINAL_INSTALLMENTS: reverse chronological equal-cents split (last installment gets remainder cents first)
          List<InstallmentSnapshot> reversed = new ArrayList<>(subsequentOpen);
          Collections.reverse(reversed);

          long totalCents = shortfall.movePointRight(2).longValueExact();
          int k = reversed.size();
          long baseCents = totalCents / k;
          long remCents = totalCents % k;

          for (int i = 0; i < k; i++) {
            long shareCents = baseCents + (i < remCents ? 1L : 0L);
            if (shareCents <= 0L) {
              continue;
            }
            BigDecimal share = BigDecimal.valueOf(shareCents, 2);
            InstallmentSnapshot target = reversed.get(i);
            updatedAmounts.put(target.id(), target.currentAmount().add(share));
            adjustments.add(
                new BalanceRedistributionLine(
                    current.id(), target.id(), share, RemainingBalanceStrategy.FINAL_INSTALLMENTS));
          }
        }
      }
    }

    validatePostConditions(
        ordered, paymentAmount, totalScheduledBefore, allocations, updatedAmounts);

    return new AllocationPlan(
        current.id(),
        effectiveAllocation,
        effectiveRemaining,
        List.copyOf(allocations),
        List.copyOf(adjustments),
        Collections.unmodifiableMap(updatedAmounts));
  }

  private static int resolveCurrentInstallmentIndex(
      List<InstallmentSnapshot> ordered,
      Map<UUID, BigDecimal> remainingById,
      UUID targetInstallmentId) {
    if (targetInstallmentId != null) {
      for (int i = 0; i < ordered.size(); i++) {
        InstallmentSnapshot snap = ordered.get(i);
        if (snap.id().equals(targetInstallmentId)) {
          if (remainingById.get(snap.id()).compareTo(ZERO) <= 0) {
            throw new ConflictException("Selected installment is already fully paid");
          }
          return i;
        }
      }
      throw new ResourceNotFoundException("Installment not found");
    }

    for (int i = 0; i < ordered.size(); i++) {
      if (remainingById.get(ordered.get(i).id()).compareTo(ZERO) > 0) {
        return i;
      }
    }
    throw new ConflictException("Sale is already fully paid");
  }

  private static List<InstallmentSnapshot> buildExcessCandidates(
      List<InstallmentSnapshot> ordered,
      Map<UUID, BigDecimal> remainingById,
      int currentIdx,
      PaymentAllocationStrategy strategy) {
    List<InstallmentSnapshot> candidates = new ArrayList<>();
    if (strategy == PaymentAllocationStrategy.PROGRESSIVE) {
      for (int i = currentIdx + 1; i < ordered.size(); i++) {
        InstallmentSnapshot snap = ordered.get(i);
        if (remainingById.get(snap.id()).compareTo(ZERO) > 0) {
          candidates.add(snap);
        }
      }
      for (int i = 0; i < currentIdx; i++) {
        InstallmentSnapshot snap = ordered.get(i);
        if (remainingById.get(snap.id()).compareTo(ZERO) > 0) {
          candidates.add(snap);
        }
      }
    } else {
      for (int i = ordered.size() - 1; i >= 0; i--) {
        if (i == currentIdx) {
          continue;
        }
        InstallmentSnapshot snap = ordered.get(i);
        if (remainingById.get(snap.id()).compareTo(ZERO) > 0) {
          candidates.add(snap);
        }
      }
    }
    return candidates;
  }

  private static void validatePostConditions(
      List<InstallmentSnapshot> ordered,
      BigDecimal paymentAmount,
      BigDecimal totalScheduledBefore,
      List<AllocationLine> allocations,
      Map<UUID, BigDecimal> updatedAmounts) {
    Set<UUID> seenInstallments = new HashSet<>();
    Map<UUID, BigDecimal> allocatedById = new HashMap<>();
    BigDecimal sumAllocated = ZERO;
    for (AllocationLine line : allocations) {
      if (!seenInstallments.add(line.installmentId())) {
        throw new IllegalStateException("Duplicate installment allocation detected");
      }
      if (line.allocatedAmount().compareTo(ZERO) <= 0) {
        throw new IllegalStateException("Non-positive allocation amount detected");
      }
      allocatedById.put(line.installmentId(), line.allocatedAmount());
      sumAllocated = sumAllocated.add(line.allocatedAmount());
    }
    if (sumAllocated.compareTo(paymentAmount) != 0) {
      throw new IllegalStateException(
          "Allocation total (" + sumAllocated + ") does not match payment amount (" + paymentAmount + ")");
    }

    BigDecimal totalScheduledAfter = ZERO;
    for (InstallmentSnapshot snap : ordered) {
      BigDecimal nextAmount = updatedAmounts.getOrDefault(snap.id(), snap.currentAmount());
      BigDecimal newPaid =
          snap.confirmedPaidAmount().add(allocatedById.getOrDefault(snap.id(), ZERO));
      if (nextAmount.compareTo(ZERO) < 0) {
        throw new IllegalStateException("Negative installment amount detected");
      }
      if (nextAmount.compareTo(newPaid) < 0) {
        throw new IllegalStateException("Installment amount fell below confirmed paid amount");
      }
      totalScheduledAfter = totalScheduledAfter.add(nextAmount);
    }
    if (totalScheduledAfter.compareTo(totalScheduledBefore) != 0) {
      throw new IllegalStateException(
          "Scheduled total changed during redistribution: before="
              + totalScheduledBefore
              + ", after="
              + totalScheduledAfter);
    }
  }

  public static BigDecimal normalize(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
  }
}
