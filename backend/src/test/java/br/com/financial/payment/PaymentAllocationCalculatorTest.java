package br.com.financial.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.payment.service.PaymentAllocationCalculator;
import br.com.financial.payment.service.PaymentAllocationCalculator.AllocationLine;
import br.com.financial.payment.service.PaymentAllocationCalculator.AllocationPlan;
import br.com.financial.payment.service.PaymentAllocationCalculator.BalanceRedistributionLine;
import br.com.financial.payment.service.PaymentAllocationCalculator.InstallmentSnapshot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentAllocationCalculatorTest {

  private static final UUID I1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID I2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final UUID I3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
  private static final UUID I4 = UUID.fromString("00000000-0000-0000-0000-000000000004");

  private List<InstallmentSnapshot> fourInstallmentsOf100() {
    return List.of(
        new InstallmentSnapshot(I1, 1, LocalDate.of(2027, 1, 15), bd("100.00"), bd("0.00")),
        new InstallmentSnapshot(I2, 2, LocalDate.of(2027, 2, 15), bd("100.00"), bd("0.00")),
        new InstallmentSnapshot(I3, 3, LocalDate.of(2027, 3, 15), bd("100.00"), bd("0.00")),
        new InstallmentSnapshot(I4, 4, LocalDate.of(2027, 4, 15), bd("100.00"), bd("0.00")));
  }

  @Test
  void shouldAllocateExactPaymentToCurrentInstallment() {
    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("400.00"), bd("0.00"), fourInstallmentsOf100(), I1, bd("100.00"), null, null);

    assertThat(plan.primaryInstallmentId()).isEqualTo(I1);
    assertThat(plan.effectiveAllocationStrategy()).isNull();
    assertThat(plan.effectiveRemainingBalanceStrategy()).isNull();
    assertThat(plan.allocations())
        .containsExactly(new AllocationLine(I1, 1, bd("100.00"), 1));
    assertThat(plan.balanceAdjustments()).isEmpty();
    assertThat(plan.updatedInstallmentAmounts()).isEmpty();
  }

  @Test
  void shouldKeepRemainingBalanceOnCurrentInstallmentForPartialPaymentByDefault() {
    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("400.00"), bd("0.00"), fourInstallmentsOf100(), I1, bd("40.00"), null, null);

    assertThat(plan.primaryInstallmentId()).isEqualTo(I1);
    assertThat(plan.effectiveRemainingBalanceStrategy())
        .isEqualTo(RemainingBalanceStrategy.KEEP_ON_INSTALLMENT);
    assertThat(plan.allocations())
        .containsExactly(new AllocationLine(I1, 1, bd("40.00"), 1));
    assertThat(plan.balanceAdjustments()).isEmpty();
    assertThat(plan.updatedInstallmentAmounts()).isEmpty();
  }

  @Test
  void shouldRequireAllocationStrategyWhenPaymentExceedsCurrentInstallment() {
    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("400.00"),
                    bd("0.00"),
                    fourInstallmentsOf100(),
                    I1,
                    bd("150.00"),
                    null,
                    null))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("PROGRESSIVE or REGRESSIVE");
  }

  @Test
  void shouldAllocateExcessProgressivelyAcrossSubsequentInstallments() {
    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("400.00"),
            bd("0.00"),
            fourInstallmentsOf100(),
            I1,
            bd("250.00"),
            PaymentAllocationStrategy.PROGRESSIVE,
            null);

    assertThat(plan.effectiveAllocationStrategy()).isEqualTo(PaymentAllocationStrategy.PROGRESSIVE);
    assertThat(plan.allocations())
        .containsExactly(
            new AllocationLine(I1, 1, bd("100.00"), 1),
            new AllocationLine(I2, 2, bd("100.00"), 2),
            new AllocationLine(I3, 3, bd("50.00"), 3));
    assertThat(plan.balanceAdjustments()).isEmpty();
  }

  @Test
  void shouldAllocateExcessRegressivelyFromLastInstallmentBackwards() {
    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("400.00"),
            bd("0.00"),
            fourInstallmentsOf100(),
            I1,
            bd("250.00"),
            PaymentAllocationStrategy.REGRESSIVE,
            null);

    assertThat(plan.effectiveAllocationStrategy()).isEqualTo(PaymentAllocationStrategy.REGRESSIVE);
    assertThat(plan.allocations())
        .containsExactly(
            new AllocationLine(I1, 1, bd("100.00"), 1),
            new AllocationLine(I4, 4, bd("100.00"), 2),
            new AllocationLine(I3, 3, bd("50.00"), 3));
  }

  @Test
  void shouldTransferPartialShortfallToNextInstallment() {
    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("400.00"),
            bd("0.00"),
            fourInstallmentsOf100(),
            I1,
            bd("40.00"),
            null,
            RemainingBalanceStrategy.NEXT_INSTALLMENT);

    assertThat(plan.allocations()).containsExactly(new AllocationLine(I1, 1, bd("40.00"), 1));
    assertThat(plan.updatedInstallmentAmounts())
        .containsEntry(I1, bd("40.00"))
        .containsEntry(I2, bd("160.00"));
    assertThat(plan.balanceAdjustments())
        .containsExactly(
            new BalanceRedistributionLine(
                I1, I2, bd("60.00"), RemainingBalanceStrategy.NEXT_INSTALLMENT));
  }

  @Test
  void shouldRedistributePartialShortfallToFinalInstallmentsWithExactRounding() {
    // Shortfall of R$ 100.00 across 3 remaining installments (I4, I3, I2) -> 33.34, 33.33, 33.33
    List<InstallmentSnapshot> list =
        List.of(
            new InstallmentSnapshot(I1, 1, LocalDate.of(2027, 1, 15), bd("150.00"), bd("0.00")),
            new InstallmentSnapshot(I2, 2, LocalDate.of(2027, 2, 15), bd("100.00"), bd("0.00")),
            new InstallmentSnapshot(I3, 3, LocalDate.of(2027, 3, 15), bd("100.00"), bd("0.00")),
            new InstallmentSnapshot(I4, 4, LocalDate.of(2027, 4, 15), bd("100.00"), bd("0.00")));

    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("450.00"),
            bd("0.00"),
            list,
            I1,
            bd("50.00"),
            null,
            RemainingBalanceStrategy.FINAL_INSTALLMENTS);

    assertThat(plan.allocations()).containsExactly(new AllocationLine(I1, 1, bd("50.00"), 1));
    assertThat(plan.updatedInstallmentAmounts())
        .containsEntry(I1, bd("50.00"))
        .containsEntry(I4, bd("133.34"))
        .containsEntry(I3, bd("133.33"))
        .containsEntry(I2, bd("133.33"));
    assertThat(plan.balanceAdjustments()).hasSize(3);

    BigDecimal totalAfter =
        plan.updatedInstallmentAmounts().values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(totalAfter).isEqualByComparingTo("450.00");
  }

  @Test
  void shouldRejectPaymentExceedingTotalOutstandingBalance() {
    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("400.00"),
                    bd("0.00"),
                    fourInstallmentsOf100(),
                    I1,
                    bd("400.01"),
                    PaymentAllocationStrategy.PROGRESSIVE,
                    null))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("exceeds total outstanding balance");
  }

  @Test
  void shouldRejectPaymentAgainstFullyPaidSale() {
    List<InstallmentSnapshot> paid =
        List.of(
            new InstallmentSnapshot(I1, 1, LocalDate.of(2027, 1, 15), bd("100.00"), bd("100.00")),
            new InstallmentSnapshot(I2, 2, LocalDate.of(2027, 2, 15), bd("100.00"), bd("100.00")));

    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("200.00"), bd("200.00"), paid, I1, bd("10.00"), null, null))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("fully paid");
  }

  @Test
  void shouldRejectZeroNegativeAndNullPaymentAmounts() {
    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("400.00"), bd("0.00"), fourInstallmentsOf100(), I1, bd("0.00"), null, null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("400.00"),
                    bd("0.00"),
                    fourInstallmentsOf100(),
                    I1,
                    bd("-50.00"),
                    null,
                    null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("400.00"), bd("0.00"), fourInstallmentsOf100(), I1, null, null, null))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void shouldRejectRedistributionWhenNoSubsequentInstallmentExists() {
    assertThatThrownBy(
            () ->
                PaymentAllocationCalculator.calculate(
                    bd("400.00"),
                    bd("0.00"),
                    fourInstallmentsOf100(),
                    I4,
                    bd("40.00"),
                    null,
                    RemainingBalanceStrategy.NEXT_INSTALLMENT))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("No subsequent open installments");
  }

  @Test
  void shouldPreservePriorPartialPaymentsWhenPayingCurrentInstallmentRemainder() {
    // I1 already has R$ 30.00 paid; paying R$ 70.00 settles it exactly
    List<InstallmentSnapshot> list =
        List.of(
            new InstallmentSnapshot(I1, 1, LocalDate.of(2027, 1, 15), bd("100.00"), bd("30.00")),
            new InstallmentSnapshot(I2, 2, LocalDate.of(2027, 2, 15), bd("100.00"), bd("0.00")));

    AllocationPlan plan =
        PaymentAllocationCalculator.calculate(
            bd("200.00"), bd("30.00"), list, I1, bd("70.00"), null, null);

    assertThat(plan.allocations()).containsExactly(new AllocationLine(I1, 1, bd("70.00"), 1));
    assertThat(plan.balanceAdjustments()).isEmpty();
  }

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }
}
