package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.installment.service.FinancialStatusService.SaleFinancialSummary;
import br.com.financial.sale.entity.SaleFinancialStatus;
import br.com.financial.sale.entity.SaleStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
  void shouldEvaluateSaleFinancialStatusByPriority() {
    InstallmentFinancialSummary paid =
        service.calculateInstallmentStatus(
            new BigDecimal("100.00"), new BigDecimal("100.00"), today.minusDays(5), today);
    InstallmentFinancialSummary pending =
        service.calculateInstallmentStatus(
            new BigDecimal("100.00"), BigDecimal.ZERO, today.plusDays(5), today);
    InstallmentFinancialSummary overdue =
        service.calculateInstallmentStatus(
            new BigDecimal("100.00"), new BigDecimal("25.00"), today.minusDays(1), today);

    // 1. CANCELLED wins even if totals are zero
    SaleFinancialSummary cancelled =
        service.calculateSaleStatus(SaleStatus.CANCELLED, new BigDecimal("100.00"), List.of(paid));
    assertThat(cancelled.financialStatus()).isEqualTo(SaleFinancialStatus.CANCELLED);

    // 2. PAID
    SaleFinancialSummary allPaid =
        service.calculateSaleStatus(
            SaleStatus.CONFIRMED, new BigDecimal("200.00"), List.of(paid, paid));
    assertThat(allPaid.financialStatus()).isEqualTo(SaleFinancialStatus.PAID);
    assertThat(allPaid.paidAmount()).isEqualByComparingTo("200.00");
    assertThat(allPaid.outstandingBalance()).isEqualByComparingTo("0.00");

    // 3. OVERDUE beats PARTIALLY_PAID
    SaleFinancialSummary hasOverdue =
        service.calculateSaleStatus(
            SaleStatus.CONFIRMED, new BigDecimal("200.00"), List.of(paid, overdue));
    assertThat(hasOverdue.financialStatus()).isEqualTo(SaleFinancialStatus.OVERDUE);

    // 4. PARTIALLY_PAID
    SaleFinancialSummary partiallyPaid =
        service.calculateSaleStatus(
            SaleStatus.CONFIRMED, new BigDecimal("200.00"), List.of(paid, pending));
    assertThat(partiallyPaid.financialStatus()).isEqualTo(SaleFinancialStatus.PARTIALLY_PAID);

    // 5. UNPAID
    SaleFinancialSummary unpaid =
        service.calculateSaleStatus(
            SaleStatus.CONFIRMED, new BigDecimal("200.00"), List.of(pending, pending));
    assertThat(unpaid.financialStatus()).isEqualTo(SaleFinancialStatus.UNPAID);
  }
}
