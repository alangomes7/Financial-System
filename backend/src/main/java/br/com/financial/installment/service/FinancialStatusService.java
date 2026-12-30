package br.com.financial.installment.service;

import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

@Service
public class FinancialStatusService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  public record InstallmentFinancialSummary(
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus status,
      boolean overdue) {}

  public record UpcomingPaymentFinancialSummary(
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus installmentStatus,
      UpcomingPaymentStatus paymentStatus,
      boolean overdue,
      boolean dueToday,
      boolean partiallyPaid,
      long daysOverdue) {

    public boolean matchesStatusFilter(UpcomingPaymentStatus filter) {
      if (filter == null) {
        return true;
      }
      return switch (filter) {
        case UPCOMING -> paymentStatus == UpcomingPaymentStatus.UPCOMING;
        case DUE_TODAY -> dueToday;
        case OVERDUE -> overdue;
        case PARTIALLY_PAID -> partiallyPaid;
        case PAID -> paymentStatus == UpcomingPaymentStatus.PAID;
      };
    }
  }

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

  public UpcomingPaymentFinancialSummary calculateUpcomingPaymentStatus(
      BigDecimal installmentAmount,
      BigDecimal confirmedPaidAmount,
      LocalDate dueDate,
      LocalDate referenceDate) {
    InstallmentFinancialSummary summary =
        calculateInstallmentStatus(installmentAmount, confirmedPaidAmount, dueDate, referenceDate);
    boolean hasOutstanding = summary.outstandingBalance().compareTo(ZERO) > 0;
    boolean dueToday = dueDate != null && hasOutstanding && dueDate.isEqual(referenceDate);
    boolean partiallyPaid = hasOutstanding && summary.paidAmount().compareTo(ZERO) > 0;
    long daysOverdue =
        summary.overdue() && dueDate != null ? ChronoUnit.DAYS.between(dueDate, referenceDate) : 0L;

    UpcomingPaymentStatus paymentStatus;
    if (!hasOutstanding) {
      paymentStatus = UpcomingPaymentStatus.PAID;
    } else if (summary.overdue()) {
      paymentStatus = UpcomingPaymentStatus.OVERDUE;
    } else if (partiallyPaid) {
      paymentStatus = UpcomingPaymentStatus.PARTIALLY_PAID;
    } else if (dueToday) {
      paymentStatus = UpcomingPaymentStatus.DUE_TODAY;
    } else {
      paymentStatus = UpcomingPaymentStatus.UPCOMING;
    }

    return new UpcomingPaymentFinancialSummary(
        summary.paidAmount(),
        summary.outstandingBalance(),
        summary.status(),
        paymentStatus,
        summary.overdue(),
        dueToday,
        partiallyPaid,
        daysOverdue);
  }

  private static BigDecimal normalizeMoney(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
  }
}
