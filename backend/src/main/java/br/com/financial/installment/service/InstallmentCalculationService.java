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

  public record GeneratedInstallment(int installmentNumber, BigDecimal amount, LocalDate dueDate) {}

  public List<GeneratedInstallment> generateSchedule(
      BigDecimal totalAmount,
      int installmentCount,
      LocalDate firstDueDate,
      Integer intervalDays) {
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
      LocalDate dueDate =
          intervalDays == null
              ? firstDueDate.plusMonths(i - 1L)
              : firstDueDate.plusDays((long) (i - 1) * intervalDays);
      schedule.add(new GeneratedInstallment(i, amount, dueDate));
    }
    return schedule;
  }
}
