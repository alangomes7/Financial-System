package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.reservation.entity.ReservationFinancialStatus;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.service.ReservationCalculationService;
import br.com.financial.reservation.service.ReservationCalculationService.ReservationFinancialSummary;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReservationCalculationServiceTest {

  private ReservationCalculationService calculationService;

  @BeforeEach
  void setUp() {
    calculationService = new ReservationCalculationService();
  }

  @Test
  void shouldDeriveUnpaidWhenNoPaymentsReceived() {
    ReservationFinancialSummary summary =
        calculationService.calculate(
            ReservationStatus.PENDING, new BigDecimal("5000.00"), BigDecimal.ZERO, 0);

    assertThat(summary.totalAmount()).isEqualByComparingTo("5000.00");
    assertThat(summary.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(summary.outstandingBalance()).isEqualByComparingTo("5000.00");
    assertThat(summary.completionPercentage()).isEqualByComparingTo("0.00");
    assertThat(summary.confirmedPaymentsCount()).isZero();
    assertThat(summary.financialStatus()).isEqualTo(ReservationFinancialStatus.UNPAID);
  }

  @Test
  void shouldCalculateFlexiblePartialPaymentStepsUpToPaidWithoutChangingLifecycle() {
    BigDecimal agreed = new BigDecimal("5000.00");

    ReservationFinancialSummary s1 =
        calculationService.calculate(ReservationStatus.PENDING, agreed, new BigDecimal("500.00"), 1);
    assertThat(s1.paidAmount()).isEqualByComparingTo("500.00");
    assertThat(s1.outstandingBalance()).isEqualByComparingTo("4500.00");
    assertThat(s1.completionPercentage()).isEqualByComparingTo("10.00");
    assertThat(s1.financialStatus()).isEqualTo(ReservationFinancialStatus.PARTIALLY_PAID);

    ReservationFinancialSummary s2 =
        calculationService.calculate(
            ReservationStatus.CONFIRMED, agreed, new BigDecimal("3500.00"), 3);
    assertThat(s2.outstandingBalance()).isEqualByComparingTo("1500.00");
    assertThat(s2.completionPercentage()).isEqualByComparingTo("70.00");
    assertThat(s2.financialStatus()).isEqualTo(ReservationFinancialStatus.PARTIALLY_PAID);

    ReservationFinancialSummary s3 =
        calculationService.calculate(ReservationStatus.SALLE, agreed, new BigDecimal("5000.00"), 4);
    assertThat(s3.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(s3.completionPercentage()).isEqualByComparingTo("100.00");
    assertThat(s3.financialStatus()).isEqualTo(ReservationFinancialStatus.PAID);
  }

  @Test
  void shouldPreserveCancelledAndClampExcessPaid() {
    ReservationFinancialSummary cancelled =
        calculationService.calculate(
            ReservationStatus.CANCELLED, new BigDecimal("1000.00"), new BigDecimal("200.00"), 1);
    assertThat(cancelled.financialStatus()).isEqualTo(ReservationFinancialStatus.CANCELLED);

    ReservationFinancialSummary clamped =
        calculationService.calculate(
            ReservationStatus.SALLE, new BigDecimal("300.00"), new BigDecimal("350.00"), 1);
    assertThat(clamped.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(clamped.completionPercentage()).isEqualByComparingTo("100.00");
    assertThat(clamped.financialStatus()).isEqualTo(ReservationFinancialStatus.PAID);
  }

  @Test
  void shouldHandleNullInputsGracefully() {
    ReservationFinancialSummary summary = calculationService.calculate(null, null, null, 0);

    assertThat(summary.totalAmount()).isEqualByComparingTo("0.00");
    assertThat(summary.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(summary.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(summary.completionPercentage()).isEqualByComparingTo("0.00");
    assertThat(summary.financialStatus()).isEqualTo(ReservationFinancialStatus.UNPAID);
  }

  @Test
  void shouldEnforceUnifiedLifecycleTransitions() {
    assertThat(ReservationStatus.PENDING.canTransitionTo(ReservationStatus.CONFIRMED)).isTrue();
    assertThat(ReservationStatus.PENDING.canTransitionTo(ReservationStatus.SALLE)).isTrue();
    assertThat(ReservationStatus.CONFIRMED.canTransitionTo(ReservationStatus.SALLE)).isTrue();
    assertThat(ReservationStatus.SALLE.canTransitionTo(ReservationStatus.CANCELLED)).isTrue();
    assertThat(ReservationStatus.CANCELLED.canTransitionTo(ReservationStatus.PENDING)).isFalse();
  }
}
