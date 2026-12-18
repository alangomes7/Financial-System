package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;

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
  void shouldDerivePendingWhenNoPaymentsReceived() {
    ReservationFinancialSummary summary =
        calculationService.calculate(
            ReservationStatus.PENDING, new BigDecimal("5000.00"), BigDecimal.ZERO, 0);

    assertThat(summary.totalAmount()).isEqualByComparingTo("5000.00");
    assertThat(summary.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(summary.outstandingBalance()).isEqualByComparingTo("5000.00");
    assertThat(summary.completionPercentage()).isEqualByComparingTo("0.00");
    assertThat(summary.confirmedPaymentsCount()).isZero();
    assertThat(summary.derivedStatus()).isEqualTo(ReservationStatus.PENDING);
  }

  @Test
  void shouldCalculateFlexiblePartialPaymentStepsUpToFullyPaid() {
    BigDecimal agreed = new BigDecimal("5000.00");

    // Step 1: 500.00 (10%)
    ReservationFinancialSummary s1 =
        calculationService.calculate(ReservationStatus.PENDING, agreed, new BigDecimal("500.00"), 1);
    assertThat(s1.paidAmount()).isEqualByComparingTo("500.00");
    assertThat(s1.outstandingBalance()).isEqualByComparingTo("4500.00");
    assertThat(s1.completionPercentage()).isEqualByComparingTo("10.00");
    assertThat(s1.derivedStatus()).isEqualTo(ReservationStatus.PARTIALLY_PAID);

    // Step 2: 500 + 1200 = 1700.00 (34%)
    ReservationFinancialSummary s2 =
        calculationService.calculate(
            s1.derivedStatus(), agreed, new BigDecimal("1700.00"), 2);
    assertThat(s2.outstandingBalance()).isEqualByComparingTo("3300.00");
    assertThat(s2.completionPercentage()).isEqualByComparingTo("34.00");
    assertThat(s2.derivedStatus()).isEqualTo(ReservationStatus.PARTIALLY_PAID);

    // Step 3: + 300 = 2000.00 (40%)
    ReservationFinancialSummary s3 =
        calculationService.calculate(
            s2.derivedStatus(), agreed, new BigDecimal("2000.00"), 3);
    assertThat(s3.outstandingBalance()).isEqualByComparingTo("3000.00");
    assertThat(s3.completionPercentage()).isEqualByComparingTo("40.00");
    assertThat(s3.derivedStatus()).isEqualTo(ReservationStatus.PARTIALLY_PAID);

    // Step 4: + 1500 = 3500.00 (70%)
    ReservationFinancialSummary s4 =
        calculationService.calculate(
            s3.derivedStatus(), agreed, new BigDecimal("3500.00"), 4);
    assertThat(s4.outstandingBalance()).isEqualByComparingTo("1500.00");
    assertThat(s4.completionPercentage()).isEqualByComparingTo("70.00");
    assertThat(s4.derivedStatus()).isEqualTo(ReservationStatus.PARTIALLY_PAID);

    // Step 5: + 1500 = 5000.00 (100% -> FULLY_PAID)
    ReservationFinancialSummary s5 =
        calculationService.calculate(
            s4.derivedStatus(), agreed, new BigDecimal("5000.00"), 5);
    assertThat(s5.paidAmount()).isEqualByComparingTo("5000.00");
    assertThat(s5.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(s5.completionPercentage()).isEqualByComparingTo("100.00");
    assertThat(s5.confirmedPaymentsCount()).isEqualTo(5);
    assertThat(s5.derivedStatus()).isEqualTo(ReservationStatus.FULLY_PAID);
  }

  @Test
  void shouldPreserveTerminalStatusesAndClampExcessPaid() {
    ReservationFinancialSummary cancelled =
        calculationService.calculate(
            ReservationStatus.CANCELLED, new BigDecimal("1000.00"), new BigDecimal("200.00"), 1);
    assertThat(cancelled.derivedStatus()).isEqualTo(ReservationStatus.CANCELLED);

    ReservationFinancialSummary delivered =
        calculationService.calculate(
            ReservationStatus.DELIVERED, new BigDecimal("1000.00"), new BigDecimal("1000.00"), 2);
    assertThat(delivered.derivedStatus()).isEqualTo(ReservationStatus.DELIVERED);
    assertThat(delivered.completionPercentage()).isEqualByComparingTo("100.00");

    ReservationFinancialSummary clamped =
        calculationService.calculate(
            ReservationStatus.PARTIALLY_PAID, new BigDecimal("300.00"), new BigDecimal("350.00"), 1);
    assertThat(clamped.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(clamped.completionPercentage()).isEqualByComparingTo("100.00");
    assertThat(clamped.derivedStatus()).isEqualTo(ReservationStatus.FULLY_PAID);
  }

  @Test
  void shouldHandleNullInputsGracefully() {
    ReservationFinancialSummary summary =
        calculationService.calculate(null, null, null, 0);

    assertThat(summary.totalAmount()).isEqualByComparingTo("0.00");
    assertThat(summary.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(summary.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(summary.completionPercentage()).isEqualByComparingTo("0.00");
    assertThat(summary.derivedStatus()).isEqualTo(ReservationStatus.PENDING);
  }
}
