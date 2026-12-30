package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.installment.service.FinancialStatusService.UpcomingPaymentFinancialSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FinancialStatusServiceTest {

  private final FinancialStatusService service = new FinancialStatusService();
  private final LocalDate today = LocalDate.of(2026, 12, 15);

  @Test
  void shouldCalculateInstallmentStatusesIncludingPartiallyPaidWhileOverdue() {
    InstallmentFinancialSummary pending =
        service.calculateInstallmentStatus(
            new BigDecimal("300.00"), BigDecimal.ZERO, today, today);
    assertThat(pending.status()).isEqualTo(InstallmentStatus.PENDING);
    assertThat(pending.overdue()).isFalse();
    assertThat(pending.outstandingBalance()).isEqualByComparingTo("300.00");

    InstallmentFinancialSummary partiallyPaid =
        service.calculateInstallmentStatus(
            new BigDecimal("300.00"), new BigDecimal("200.00"), today.plusDays(5), today);
    assertThat(partiallyPaid.status()).isEqualTo(InstallmentStatus.PARTIALLY_PAID);
    assertThat(partiallyPaid.overdue()).isFalse();
    assertThat(partiallyPaid.outstandingBalance()).isEqualByComparingTo("100.00");

    InstallmentFinancialSummary partiallyPaidAndOverdue =
        service.calculateInstallmentStatus(
            new BigDecimal("300.00"), new BigDecimal("100.00"), today.minusDays(1), today);
    assertThat(partiallyPaidAndOverdue.status()).isEqualTo(InstallmentStatus.PARTIALLY_PAID);
    assertThat(partiallyPaidAndOverdue.overdue()).isTrue();
    assertThat(partiallyPaidAndOverdue.outstandingBalance()).isEqualByComparingTo("200.00");

    InstallmentFinancialSummary overdue =
        service.calculateInstallmentStatus(
            new BigDecimal("300.00"), BigDecimal.ZERO, today.minusDays(1), today);
    assertThat(overdue.status()).isEqualTo(InstallmentStatus.OVERDUE);
    assertThat(overdue.overdue()).isTrue();

    InstallmentFinancialSummary paid =
        service.calculateInstallmentStatus(
            new BigDecimal("300.00"), new BigDecimal("300.00"), today.minusDays(10), today);
    assertThat(paid.status()).isEqualTo(InstallmentStatus.PAID);
    assertThat(paid.overdue()).isFalse();
    assertThat(paid.outstandingBalance()).isEqualByComparingTo("0.00");
  }

  @Test
  void shouldHandleNullDueDateAsNotOverdue() {
    InstallmentFinancialSummary summary =
        service.calculateInstallmentStatus(
            new BigDecimal("200.00"), BigDecimal.ZERO, null, today);
    assertThat(summary.status()).isEqualTo(InstallmentStatus.PENDING);
    assertThat(summary.overdue()).isFalse();
    assertThat(summary.outstandingBalance()).isEqualByComparingTo("200.00");
  }

  @Test
  void shouldCalculateUpcomingPaymentStatusesWithBigDecimalPrecision() {
    UpcomingPaymentFinancialSummary upcoming =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("150.00"), BigDecimal.ZERO, today.plusDays(1), today);
    assertThat(upcoming.paymentStatus()).isEqualTo(UpcomingPaymentStatus.UPCOMING);
    assertThat(upcoming.overdue()).isFalse();
    assertThat(upcoming.dueToday()).isFalse();
    assertThat(upcoming.partiallyPaid()).isFalse();
    assertThat(upcoming.daysOverdue()).isZero();
    assertThat(upcoming.outstandingBalance()).isEqualByComparingTo("150.00");

    UpcomingPaymentFinancialSummary dueToday =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("150.00"), BigDecimal.ZERO, today, today);
    assertThat(dueToday.paymentStatus()).isEqualTo(UpcomingPaymentStatus.DUE_TODAY);
    assertThat(dueToday.dueToday()).isTrue();
    assertThat(dueToday.overdue()).isFalse();
    assertThat(dueToday.partiallyPaid()).isFalse();
    assertThat(dueToday.matchesStatusFilter(UpcomingPaymentStatus.DUE_TODAY)).isTrue();
    assertThat(dueToday.matchesStatusFilter(UpcomingPaymentStatus.UPCOMING)).isFalse();

    UpcomingPaymentFinancialSummary overdue =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("150.00"), BigDecimal.ZERO, today.minusDays(4), today);
    assertThat(overdue.paymentStatus()).isEqualTo(UpcomingPaymentStatus.OVERDUE);
    assertThat(overdue.overdue()).isTrue();
    assertThat(overdue.daysOverdue()).isEqualTo(4L);
    assertThat(overdue.partiallyPaid()).isFalse();

    UpcomingPaymentFinancialSummary partialUpcoming =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("100.10"), new BigDecimal("33.37"), today.plusDays(7), today);
    assertThat(partialUpcoming.paymentStatus()).isEqualTo(UpcomingPaymentStatus.PARTIALLY_PAID);
    assertThat(partialUpcoming.partiallyPaid()).isTrue();
    assertThat(partialUpcoming.overdue()).isFalse();
    assertThat(partialUpcoming.dueToday()).isFalse();
    assertThat(partialUpcoming.paidAmount()).isEqualByComparingTo("33.37");
    assertThat(partialUpcoming.outstandingBalance()).isEqualByComparingTo("66.73");
    assertThat(partialUpcoming.matchesStatusFilter(UpcomingPaymentStatus.PARTIALLY_PAID)).isTrue();
    assertThat(partialUpcoming.matchesStatusFilter(UpcomingPaymentStatus.UPCOMING)).isFalse();

    UpcomingPaymentFinancialSummary partialOverdue =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("300.00"), new BigDecimal("100.00"), today.minusDays(2), today);
    assertThat(partialOverdue.paymentStatus()).isEqualTo(UpcomingPaymentStatus.OVERDUE);
    assertThat(partialOverdue.overdue()).isTrue();
    assertThat(partialOverdue.partiallyPaid()).isTrue();
    assertThat(partialOverdue.daysOverdue()).isEqualTo(2L);
    assertThat(partialOverdue.matchesStatusFilter(UpcomingPaymentStatus.OVERDUE)).isTrue();
    assertThat(partialOverdue.matchesStatusFilter(UpcomingPaymentStatus.PARTIALLY_PAID)).isTrue();

    UpcomingPaymentFinancialSummary partialDueToday =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("300.00"), new BigDecimal("100.00"), today, today);
    assertThat(partialDueToday.paymentStatus()).isEqualTo(UpcomingPaymentStatus.PARTIALLY_PAID);
    assertThat(partialDueToday.dueToday()).isTrue();
    assertThat(partialDueToday.partiallyPaid()).isTrue();
    assertThat(partialDueToday.matchesStatusFilter(UpcomingPaymentStatus.DUE_TODAY)).isTrue();
    assertThat(partialDueToday.matchesStatusFilter(UpcomingPaymentStatus.PARTIALLY_PAID)).isTrue();

    UpcomingPaymentFinancialSummary paid =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("150.00"), new BigDecimal("150.00"), today.minusDays(5), today);
    assertThat(paid.paymentStatus()).isEqualTo(UpcomingPaymentStatus.PAID);
    assertThat(paid.overdue()).isFalse();
    assertThat(paid.dueToday()).isFalse();
    assertThat(paid.partiallyPaid()).isFalse();
    assertThat(paid.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(paid.matchesStatusFilter(UpcomingPaymentStatus.PAID)).isTrue();

    UpcomingPaymentFinancialSummary nullDue =
        service.calculateUpcomingPaymentStatus(
            new BigDecimal("200.00"), BigDecimal.ZERO, null, today);
    assertThat(nullDue.paymentStatus()).isEqualTo(UpcomingPaymentStatus.UPCOMING);
    assertThat(nullDue.overdue()).isFalse();
    assertThat(nullDue.dueToday()).isFalse();
  }
}
