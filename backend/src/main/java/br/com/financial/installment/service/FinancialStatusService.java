package br.com.financial.installment.service;

import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.sale.entity.SaleFinancialStatus;
import br.com.financial.sale.entity.SaleStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class FinancialStatusService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  public record InstallmentFinancialSummary(
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus status,
      boolean overdue) {}

  public record SaleFinancialSummary(
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      SaleFinancialStatus financialStatus) {}

  public InstallmentFinancialSummary calculateInstallmentStatus(
      BigDecimal installmentAmount,
      BigDecimal confirmedPaidAmount,
      LocalDate dueDate,
      LocalDate referenceDate) {
    BigDecimal total = normalizeMoney(installmentAmount);
    BigDecimal paid = normalizeMoney(confirmedPaidAmount);
    BigDecimal outstanding = total.subtract(paid).max(ZERO).setScale(2, RoundingMode.UNNECESSARY);
    boolean overdue = outstanding.compareTo(ZERO) > 0 && dueDate.isBefore(referenceDate);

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

  public SaleFinancialSummary calculateSaleStatus(
      SaleStatus saleStatus,
      BigDecimal saleTotalAmount,
      List<InstallmentFinancialSummary> installmentSummaries) {
    BigDecimal totalPaid;
    BigDecimal totalOutstanding;
    boolean anyOverdue = false;

    if (installmentSummaries == null || installmentSummaries.isEmpty()) {
      totalPaid = ZERO;
      totalOutstanding = normalizeMoney(saleTotalAmount);
    } else {
      totalPaid = ZERO;
      totalOutstanding = ZERO;
      for (InstallmentFinancialSummary summary : installmentSummaries) {
        totalPaid = totalPaid.add(summary.paidAmount());
        totalOutstanding = totalOutstanding.add(summary.outstandingBalance());
        if (summary.overdue()) {
          anyOverdue = true;
        }
      }
      totalPaid = totalPaid.setScale(2, RoundingMode.UNNECESSARY);
      totalOutstanding = totalOutstanding.setScale(2, RoundingMode.UNNECESSARY);
    }

    SaleFinancialStatus financialStatus;
    if (saleStatus == SaleStatus.CANCELLED) {
      financialStatus = SaleFinancialStatus.CANCELLED;
    } else if (totalOutstanding.compareTo(ZERO) == 0) {
      financialStatus = SaleFinancialStatus.PAID;
    } else if (anyOverdue) {
      financialStatus = SaleFinancialStatus.OVERDUE;
    } else if (totalPaid.compareTo(ZERO) > 0) {
      financialStatus = SaleFinancialStatus.PARTIALLY_PAID;
    } else {
      financialStatus = SaleFinancialStatus.UNPAID;
    }

    return new SaleFinancialSummary(totalPaid, totalOutstanding, financialStatus);
  }

  private static BigDecimal normalizeMoney(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.UNNECESSARY);
  }
}
