package br.com.financial.installment.service;

import br.com.financial.installment.entity.InstallmentStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

@Service
public class FinancialStatusService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  public record InstallmentFinancialSummary(
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus status,
      boolean overdue) {}

  public InstallmentFinancialSummary calculateInstallmentStatus(
      BigDecimal installmentAmount,
      BigDecimal confirmedPaidAmount,
      LocalDate dueDate,
      LocalDate referenceDate) {
    BigDecimal total = normalizeMoney(installmentAmount);
    BigDecimal paid = normalizeMoney(confirmedPaidAmount);
    BigDecimal outstanding = total.subtract(paid).max(ZERO).setScale(2, RoundingMode.UNNECESSARY);
    boolean overdue =
        dueDate != null && outstanding.compareTo(ZERO) > 0 && dueDate.isBefore(referenceDate);

    InstallmentStatus status;
    if (outstanding.compareTo(ZERO) == 0) {
      status = InstallmentStatus.PAID;
    } else if (paid.compareTo(ZERO) > 0) {
      status = InstallmentStatus.PARTIALLY_PAID;
    } else if (overdue) {
      status = InstallmentStatus.OVERDUE;
    } else {
      status = InstallmentStatus.PENDING;
    }

    return new InstallmentFinancialSummary(paid, outstanding, status, overdue);
  }

  private static BigDecimal normalizeMoney(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
  }
}
