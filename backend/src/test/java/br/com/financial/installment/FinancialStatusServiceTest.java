package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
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
}
