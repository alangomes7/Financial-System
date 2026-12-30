package br.com.financial.installment.service;

import br.com.financial.common.exception.BadRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class InstallmentCalculationService {

  public static final int MIN_PAYMENT_DAY = 1;
  public static final int MAX_PAYMENT_DAY = 31;
  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  public record GeneratedInstallment(
      int installmentNumber,
      BigDecimal amount,
      LocalDate dueDate,
      boolean manualAmount,
      String description,
      UUID existingId) {

    public GeneratedInstallment(int installmentNumber, BigDecimal amount, LocalDate dueDate) {
      this(installmentNumber, amount, dueDate, false, null, null);
    }
  }

  public record CustomInstallmentSpec(
      UUID existingId,
      BigDecimal amount,
      boolean manualAmount,
      LocalDate dueDate,
      String description) {

    public CustomInstallmentSpec(
        BigDecimal amount, boolean manualAmount, LocalDate dueDate, String description) {
      this(null, amount, manualAmount, dueDate, description);
    }
  }

  public record ScheduleCalculationSummary(
      List<GeneratedInstallment> installments,
      BigDecimal totalSaleAmount,
      BigDecimal totalManualAmount,
      BigDecimal totalAutomaticAmount,
      BigDecimal totalScheduledAmount,
      BigDecimal remainingUnscheduledBalance,
      BigDecimal differenceFromTotal) {}

  public List<GeneratedInstallment> generateSchedule(
      BigDecimal totalAmount,
      int installmentCount,
      LocalDate firstDueDate,
      Integer intervalDays) {
    return generateSchedule(totalAmount, installmentCount, firstDueDate, intervalDays, null);
  }

  public List<GeneratedInstallment> generateSchedule(
      BigDecimal totalAmount,
      int installmentCount,
      LocalDate firstDueDate,
      Integer intervalDays,
      Integer paymentDay) {
    if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) < 0) {
      throw new BadRequestException("Total amount must be non-negative");
    }
    if (installmentCount < 1) {
      throw new BadRequestException("Installment count must be at least 1");
    }
    if (firstDueDate == null) {
      throw new BadRequestException("First due date is required");
    }
    if (intervalDays != null && intervalDays < 1) {
      throw new BadRequestException("Installment interval days must be at least 1");
    }
    if (paymentDay != null) {
      validatePaymentDay(paymentDay);
    }

    BigDecimal normalizedTotal = normalizeMoneyExactOrHalfUp(totalAmount);
    if (normalizedTotal.compareTo(BigDecimal.ZERO) == 0) {
      if (installmentCount > 1) {
        throw new BadRequestException(
            "Cannot split a zero-total sale into multiple installments");
      }
      return List.of(
          new GeneratedInstallment(1, ZERO, firstDueDate, false, null, null));
    }

    long totalCents = normalizedTotal.movePointRight(2).longValueExact();
    if (totalCents < installmentCount) {
      throw new BadRequestException(
          "Sale total is too small to split into " + installmentCount + " installments");
    }

    long baseCents = totalCents / installmentCount;
    long remainderCents = totalCents % installmentCount;

    List<GeneratedInstallment> schedule = new ArrayList<>(installmentCount);
    for (int i = 1; i <= installmentCount; i++) {
      long cents = baseCents + (i <= remainderCents ? 1 : 0);
      BigDecimal amount = BigDecimal.valueOf(cents, 2);
      LocalDate dueDate = resolveAutoDueDate(firstDueDate, intervalDays, paymentDay, i - 1);
      schedule.add(new GeneratedInstallment(i, amount, dueDate, false, null, null));
    }
    return schedule;
  }

  /**
   * Generates an equal-installment schedule assigning any rounding difference to the FINAL
   * installment so that the sum matches {@code totalAmount} to the exact cent.
   *
   * <p>Returns an empty list when {@code totalAmount} is zero (e.g., fully paid by down payment).
   */
  public List<GeneratedInstallment> generateScheduleWithFinalRounding(
      BigDecimal totalAmount,
      int installmentCount,
      LocalDate firstDueDate,
      Integer intervalDays,
      Integer paymentDay) {
    if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) < 0) {
      throw new BadRequestException("Total amount must be non-negative");
    }
    if (installmentCount < 1) {
      throw new BadRequestException("Installment count must be at least 1");
    }
    if (firstDueDate == null) {
      throw new BadRequestException("First due date is required");
    }
    if (intervalDays != null && intervalDays < 1) {
      throw new BadRequestException("Installment interval days must be at least 1");
    }
    if (paymentDay != null) {
      validatePaymentDay(paymentDay);
    }

    BigDecimal normalizedTotal = normalizeMoneyExactOrHalfUp(totalAmount);
    long totalCents = normalizedTotal.movePointRight(2).longValueExact();
    if (totalCents == 0L) {
      return List.of();
    }
    if (totalCents < installmentCount) {
      throw new BadRequestException(
          "Remaining balance ("
              + normalizedTotal
              + ") is too small to split into "
              + installmentCount
              + " installments");
    }

    BigDecimal baseBd =
        normalizedTotal.divide(BigDecimal.valueOf(installmentCount), 2, RoundingMode.HALF_UP);
    long baseCents = baseBd.movePointRight(2).longValueExact();
    long priorAllocated = baseCents * (installmentCount - 1L);
    long lastCents = totalCents - priorAllocated;

    if (baseCents <= 0L || lastCents <= 0L) {
      long floorBase = totalCents / installmentCount;
      baseCents = floorBase;
      lastCents = totalCents - (floorBase * (installmentCount - 1L));
    }

    List<GeneratedInstallment> schedule = new ArrayList<>(installmentCount);
    for (int i = 1; i <= installmentCount; i++) {
      long cents = (i == installmentCount) ? lastCents : baseCents;
      BigDecimal amount = BigDecimal.valueOf(cents, 2);
      LocalDate dueDate = resolveAutoDueDate(firstDueDate, intervalDays, paymentDay, i - 1);
      schedule.add(new GeneratedInstallment(i, amount, dueDate, false, null, null));
    }
    return schedule;
  }

  /**
   * Authoritative bidirectional automatic distribution and validation for custom installment
   * schedules.
   *
   * <ul>
   *   <li>Never modifies manually configured installment amounts.
   *   <li>Distributes remaining balance across all non-manual installments regardless of whether
   *       manual installments are at the beginning, middle, end, or any combination.
   *   <li>Applies any cent rounding difference on the final automatically calculated installment so
   *       the total matches {@code totalAmount} to the exact cent.
   *   <li>Rejects negative amounts, negative remaining balances, insufficient balance to cover
   *       automatic installments, or all-manual schedules whose sum does not match {@code
   *       totalAmount}.
   * </ul>
   */
  public ScheduleCalculationSummary generateCustomSchedule(
      BigDecimal totalAmount,
      List<CustomInstallmentSpec> specs,
      LocalDate defaultFirstDueDate,
      Integer intervalDays,
      Integer paymentDay) {
    if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) < 0) {
      throw new BadRequestException("Total amount must be non-negative");
    }
    if (specs == null || specs.isEmpty()) {
      throw new BadRequestException("At least one installment must be configured");
    }
    if (specs.size() > 120) {
      throw new BadRequestException("Installment count cannot exceed 120");
    }
    if (intervalDays != null && intervalDays < 1) {
      throw new BadRequestException("Installment interval days must be at least 1");
    }
    if (paymentDay != null) {
      validatePaymentDay(paymentDay);
    }

    BigDecimal normalizedTotal = normalizeMoneyExactOrHalfUp(totalAmount);
    long totalCents = normalizedTotal.movePointRight(2).longValueExact();

    int n = specs.size();
    long manualCentsSum = 0L;
    List<Integer> autoIndices = new ArrayList<>();
    BigDecimal[] resolvedAmounts = new BigDecimal[n];

    for (int i = 0; i < n; i++) {
      CustomInstallmentSpec spec = specs.get(i);
      if (spec == null) {
        throw new BadRequestException("Installment configuration at position " + (i + 1) + " is missing");
      }
      if (spec.manualAmount()) {
        if (spec.amount() == null) {
          throw new BadRequestException(
              "Manually configured installment #" + (i + 1) + " requires an explicit amount");
        }
        BigDecimal manualAmt = normalizeMoneyExactOrHalfUp(spec.amount());
        if (manualAmt.compareTo(ZERO) < 0) {
          throw new BadRequestException(
              "Installment #" + (i + 1) + " cannot have a negative amount");
        }
        if (normalizedTotal.compareTo(ZERO) > 0 && manualAmt.compareTo(ZERO) == 0) {
          throw new BadRequestException(
              "Installment #" + (i + 1) + " amount must be greater than zero");
        }
        resolvedAmounts[i] = manualAmt;
        manualCentsSum += manualAmt.movePointRight(2).longValueExact();
      } else {
        if (spec.amount() != null && spec.amount().compareTo(BigDecimal.ZERO) < 0) {
          throw new BadRequestException(
              "Installment #" + (i + 1) + " cannot have a negative amount");
        }
        autoIndices.add(i);
      }
    }

    long remainingCents = totalCents - manualCentsSum;
    if (remainingCents < 0) {
      BigDecimal exceededBy = BigDecimal.valueOf(-remainingCents, 2);
      throw new BadRequestException(
          "Manually configured installments ("
              + BigDecimal.valueOf(manualCentsSum, 2)
              + ") exceed the sale total ("
              + normalizedTotal
              + ") by "
              + exceededBy);
    }

    if (autoIndices.isEmpty()) {
      if (remainingCents != 0) {
        BigDecimal scheduled = BigDecimal.valueOf(manualCentsSum, 2);
        BigDecimal diff = BigDecimal.valueOf(remainingCents, 2);
        throw new BadRequestException(
            "All installments are manually configured, but their total ("
                + scheduled
                + ") does not match the sale total ("
                + normalizedTotal
                + "). Remaining unscheduled balance: "
                + diff);
      }
    } else {
      int autoCount = autoIndices.size();
      if (totalCents == 0) {
        if (n > 1) {
          throw new BadRequestException(
              "Cannot split a zero-total sale into multiple installments");
        }
        resolvedAmounts[autoIndices.getFirst()] = ZERO;
      } else {
        if (remainingCents < autoCount) {
          throw new BadRequestException(
              "Remaining balance ("
                  + BigDecimal.valueOf(remainingCents, 2)
                  + ") is insufficient to distribute positive amounts across "
                  + autoCount
                  + " automatic installment(s)");
        }
        // Round baseline automatic amount to nearest cent (e.g. 5500 / 6 -> 916.67) and adjust
        // the rounding difference on the final automatically calculated installment, ensuring
        // non-negative positive values and exact total sum.
        BigDecimal remainingBd = BigDecimal.valueOf(remainingCents, 2);
        BigDecimal baseBd =
            remainingBd.divide(BigDecimal.valueOf(autoCount), 2, RoundingMode.HALF_UP);
        long baseCents = baseBd.movePointRight(2).longValueExact();
        long priorAllocated = baseCents * (autoCount - 1L);
        long lastAutoCents = remainingCents - priorAllocated;

        if (baseCents <= 0 || lastAutoCents <= 0) {
          // Fallback to floor division + remainder on last automatic installment when HALF_UP
          // would starve the final automatic installment on tiny cent balances (e.g. 0.05 / 3).
          long floorBase = remainingCents / autoCount;
          long rem = remainingCents - (floorBase * (autoCount - 1L));
          baseCents = floorBase;
          lastAutoCents = rem;
        }

        for (int idx = 0; idx < autoCount; idx++) {
          int targetPos = autoIndices.get(idx);
          long cents = (idx == autoCount - 1) ? lastAutoCents : baseCents;
          if (cents <= 0) {
            throw new BadRequestException(
                "Automatic distribution produced a non-positive installment amount");
          }
          resolvedAmounts[targetPos] = BigDecimal.valueOf(cents, 2);
        }
      }
    }

    List<GeneratedInstallment> generated = new ArrayList<>(n);
    long autoCentsSum = 0L;
    for (int i = 0; i < n; i++) {
      CustomInstallmentSpec spec = specs.get(i);
      BigDecimal amt = resolvedAmounts[i];
      if (!spec.manualAmount()) {
        autoCentsSum += amt.movePointRight(2).longValueExact();
      }
      LocalDate dueDate =
          spec.dueDate() != null
              ? spec.dueDate()
              : (defaultFirstDueDate != null
                  ? resolveAutoDueDate(defaultFirstDueDate, intervalDays, paymentDay, i)
                  : null);
      String desc = trimDescription(spec.description());
      generated.add(
          new GeneratedInstallment(
              i + 1, amt, dueDate, spec.manualAmount(), desc, spec.existingId()));
    }

    long scheduledCents = manualCentsSum + autoCentsSum;
    if (scheduledCents != totalCents) {
      throw new BadRequestException(
          "Scheduled installments sum ("
              + BigDecimal.valueOf(scheduledCents, 2)
              + ") must equal the sale total ("
              + normalizedTotal
              + ")");
    }

    BigDecimal manualBd = BigDecimal.valueOf(manualCentsSum, 2);
    BigDecimal autoBd = BigDecimal.valueOf(autoCentsSum, 2);
    BigDecimal scheduledBd = BigDecimal.valueOf(scheduledCents, 2);

    return new ScheduleCalculationSummary(
        generated, normalizedTotal, manualBd, autoBd, scheduledBd, ZERO, ZERO);
  }

  public List<LocalDate> recalculateMonthlyDueDates(
      int count, LocalDate firstDueDate, int paymentDay) {
    if (count < 1) {
      throw new BadRequestException("Installment count must be at least 1");
    }
    if (firstDueDate == null) {
      throw new BadRequestException("First due date is required");
    }
    validatePaymentDay(paymentDay);
    List<LocalDate> dueDates = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      dueDates.add(calculateMonthlyDueDate(firstDueDate, i, paymentDay));
    }
    return dueDates;
  }

  public void validatePaymentDay(int paymentDay) {
    if (paymentDay < MIN_PAYMENT_DAY || paymentDay > MAX_PAYMENT_DAY) {
      throw new BadRequestException(
          "Payment day must be between " + MIN_PAYMENT_DAY + " and " + MAX_PAYMENT_DAY);
    }
  }

  public LocalDate resolveDueDateForMonth(YearMonth targetMonth, int paymentDay) {
    if (targetMonth == null) {
      throw new BadRequestException("Target month is required");
    }
    validatePaymentDay(paymentDay);
    int effectiveDay = Math.min(paymentDay, targetMonth.lengthOfMonth());
    return targetMonth.atDay(effectiveDay);
  }

  public LocalDate calculateMonthlyDueDate(
      LocalDate firstDueDate, int monthOffset, int paymentDay) {
    if (firstDueDate == null) {
      throw new BadRequestException("First due date is required");
    }
    if (monthOffset < 0) {
      throw new BadRequestException("Month offset must be non-negative");
    }
    validatePaymentDay(paymentDay);
    if (monthOffset == 0) {
      return firstDueDate;
    }
    YearMonth targetMonth = YearMonth.from(firstDueDate).plusMonths(monthOffset);
    return resolveDueDateForMonth(targetMonth, paymentDay);
  }

  private LocalDate resolveAutoDueDate(
      LocalDate firstDueDate, Integer intervalDays, Integer paymentDay, int zeroBasedIndex) {
    if (firstDueDate == null) {
      return null;
    }
    if (paymentDay != null) {
      return calculateMonthlyDueDate(firstDueDate, zeroBasedIndex, paymentDay);
    }
    if (intervalDays == null) {
      return firstDueDate.plusMonths(zeroBasedIndex);
    }
    return firstDueDate.plusDays((long) zeroBasedIndex * intervalDays);
  }

  private static BigDecimal normalizeMoneyExactOrHalfUp(BigDecimal value) {
    if (value.scale() > 2) {
      try {
        return value.setScale(2, RoundingMode.UNNECESSARY);
      } catch (ArithmeticException ex) {
        throw new BadRequestException(
            "Monetary values must have at most two decimal places: " + value.toPlainString());
      }
    }
    return value.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static String trimDescription(String raw) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    String t = raw.trim();
    return t.length() > 180 ? t.substring(0, 180) : t;
  }
}
