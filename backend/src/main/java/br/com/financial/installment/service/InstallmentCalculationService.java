package br.com.financial.installment.service;

import br.com.financial.common.exception.BadRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class InstallmentCalculationService {

  public static final int MIN_PAYMENT_DAY = 1;
  public static final int MAX_PAYMENT_DAY = 28;

  public record GeneratedInstallment(int installmentNumber, BigDecimal amount, LocalDate dueDate) {}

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
    if (paymentDay != null && (paymentDay < MIN_PAYMENT_DAY || paymentDay > MAX_PAYMENT_DAY)) {
      throw new BadRequestException(
          "Payment day must be between " + MIN_PAYMENT_DAY + " and " + MAX_PAYMENT_DAY);
    }

    BigDecimal normalizedTotal = totalAmount.setScale(2, RoundingMode.UNNECESSARY);
    if (normalizedTotal.compareTo(BigDecimal.ZERO) == 0) {
      if (installmentCount > 1) {
        throw new BadRequestException(
            "Cannot split a zero-total sale into multiple installments");
      }
      return List.of(
          new GeneratedInstallment(1, BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY), firstDueDate));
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
      LocalDate dueDate;
      if (paymentDay != null) {
        dueDate = calculateMonthlyDueDate(firstDueDate, i - 1, paymentDay);
      } else if (intervalDays == null) {
        dueDate = firstDueDate.plusMonths(i - 1L);
      } else {
        dueDate = firstDueDate.plusDays((long) (i - 1) * intervalDays);
      }
      schedule.add(new GeneratedInstallment(i, amount, dueDate));
    }
    return schedule;
  }

  public List<LocalDate> recalculateMonthlyDueDates(
      int count, LocalDate firstDueDate, int paymentDay) {
    if (count < 1) {
      throw new BadRequestException("Installment count must be at least 1");
    }
    if (firstDueDate == null) {
      throw new BadRequestException("First due date is required");
    }
    if (paymentDay < MIN_PAYMENT_DAY || paymentDay > MAX_PAYMENT_DAY) {
      throw new BadRequestException(
          "Payment day must be between " + MIN_PAYMENT_DAY + " and " + MAX_PAYMENT_DAY);
    }
    List<LocalDate> dueDates = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      dueDates.add(calculateMonthlyDueDate(firstDueDate, i, paymentDay));
    }
    return dueDates;
  }

  private static LocalDate calculateMonthlyDueDate(
      LocalDate firstDueDate, int monthOffset, int paymentDay) {
    if (monthOffset == 0) {
      return firstDueDate;
    }
    return firstDueDate.plusMonths(monthOffset).withDayOfMonth(paymentDay);
  }
}
