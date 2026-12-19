package br.com.financial.payment;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.installment.entity.Installment;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.service.PaymentSequenceCalculator;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentSequenceCalculatorTest {

  @Test
  void shouldComputeSalePaymentSequencesWithPartialPaymentsAndCancelledExclusion() {
    Installment i1 = installment(new BigDecimal("100.00"));
    Installment i2 = installment(new BigDecimal("100.00"));
    Installment i3 = installment(new BigDecimal("100.00"));

    // Two partial payments on installment 1 + cancelled payment + open installments 2 and 3 -> 1/4, 2/4
    Payment p1 = salePayment(i1.getId(), new BigDecimal("40.00"), PaymentStatus.CONFIRMED, "2026-01-05T10:00:00Z");
    Payment pCancelled = salePayment(i1.getId(), new BigDecimal("30.00"), PaymentStatus.CANCELLED, "2026-01-06T10:00:00Z");
    Payment p2 = salePayment(i1.getId(), new BigDecimal("60.00"), PaymentStatus.CONFIRMED, "2026-01-07T10:00:00Z");

    Map<UUID, PaymentPosition> partialPositions =
        PaymentSequenceCalculator.computeForSale(List.of(i1, i2, i3), List.of(p1, pCancelled, p2));
    assertThat(partialPositions.get(p1.getId())).isEqualTo(new PaymentPosition(1, 4));
    assertThat(partialPositions.get(p2.getId())).isEqualTo(new PaymentPosition(2, 4));
    assertThat(partialPositions).doesNotContainKey(pCancelled.getId());

    // Settling remaining two installments completes sequence at 4/4
    Payment p3 = salePayment(i2.getId(), new BigDecimal("100.00"), PaymentStatus.CONFIRMED, "2026-02-05T10:00:00Z");
    Payment p4 = salePayment(i3.getId(), new BigDecimal("100.00"), PaymentStatus.CONFIRMED, "2026-03-05T10:00:00Z");
    Map<UUID, PaymentPosition> settledPositions =
        PaymentSequenceCalculator.computeForSale(
            List.of(i1, i2, i3), List.of(p1, pCancelled, p2, p3, p4));
    assertThat(settledPositions.get(p1.getId())).isEqualTo(new PaymentPosition(1, 4));
    assertThat(settledPositions.get(p2.getId())).isEqualTo(new PaymentPosition(2, 4));
    assertThat(settledPositions.get(p3.getId())).isEqualTo(new PaymentPosition(3, 4));
    assertThat(settledPositions.get(p4.getId())).isEqualTo(new PaymentPosition(4, 4));
  }

  @Test
  void shouldComputeReservationPaymentSequencesForFlexibleAndInstallmentPlans() {
    Reservation flex = new Reservation();
    flex.setId(UUID.randomUUID());
    flex.setTotalAmount(new BigDecimal("500.00"));
    flex.setStatus(ReservationStatus.PARTIALLY_PAID);

    // Flexible reservation without installments: 2 payments received + remaining balance -> 1/3, 2/3
    ReservationPayment fp1 =
        reservationPayment(null, new BigDecimal("150.00"), PaymentStatus.CONFIRMED, "2026-04-01T10:00:00Z");
    ReservationPayment fp2 =
        reservationPayment(null, new BigDecimal("200.00"), PaymentStatus.CONFIRMED, "2026-04-10T10:00:00Z");
    Map<UUID, PaymentPosition> flexPartial =
        PaymentSequenceCalculator.computeForReservation(flex, List.of(), List.of(fp2, fp1));
    assertThat(flexPartial.get(fp1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(flexPartial.get(fp2.getId())).isEqualTo(new PaymentPosition(2, 3));

    // Final payment settles total -> 1/3, 2/3, 3/3
    flex.setStatus(ReservationStatus.FULLY_PAID);
    ReservationPayment fp3 =
        reservationPayment(null, new BigDecimal("150.00"), PaymentStatus.CONFIRMED, "2026-04-20T10:00:00Z");
    Map<UUID, PaymentPosition> flexFull =
        PaymentSequenceCalculator.computeForReservation(flex, List.of(), List.of(fp3, fp1, fp2));
    assertThat(flexFull.get(fp1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(flexFull.get(fp2.getId())).isEqualTo(new PaymentPosition(2, 3));
    assertThat(flexFull.get(fp3.getId())).isEqualTo(new PaymentPosition(3, 3));

    // Deleting fp2 renumbers remaining payments cleanly -> fp1=1/3, fp3=2/3 (balance reopened)
    flex.setStatus(ReservationStatus.PARTIALLY_PAID);
    Map<UUID, PaymentPosition> afterDelete =
        PaymentSequenceCalculator.computeForReservation(flex, List.of(), List.of(fp3, fp1));
    assertThat(afterDelete.get(fp1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(afterDelete.get(fp3.getId())).isEqualTo(new PaymentPosition(2, 3));
  }

  @Test
  void shouldDistinguishReservationPaymentsFromInstallmentNumbers() {
    Reservation res = new Reservation();
    res.setId(UUID.randomUUID());
    res.setTotalAmount(new BigDecimal("1000.00"));
    res.setStatus(ReservationStatus.PARTIALLY_PAID);

    ReservationInstallment ri1 = resInstallment(1, new BigDecimal("500.00"));
    ReservationInstallment ri2 = resInstallment(2, new BigDecimal("500.00"));

    // Two partial payments on Installment 1, plus Installment 2 unpaid -> expectedPayments = 3 (1/3, 2/3)
    ReservationPayment p1 =
        reservationPayment(ri1.getId(), new BigDecimal("200.00"), PaymentStatus.CONFIRMED, "2026-05-01T10:00:00Z");
    ReservationPayment p2 =
        reservationPayment(ri1.getId(), new BigDecimal("300.00"), PaymentStatus.CONFIRMED, "2026-05-05T10:00:00Z");

    Map<UUID, PaymentPosition> positions =
        PaymentSequenceCalculator.computeForReservation(
            res, List.of(ri1, ri2), List.of(p2, p1));
    assertThat(positions.get(p1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(positions.get(p2.getId())).isEqualTo(new PaymentPosition(2, 3));
  }

  private static Installment installment(BigDecimal amount) {
    Installment inst = new Installment();
    inst.setId(UUID.randomUUID());
    inst.setAmount(amount);
    return inst;
  }

  private static ReservationInstallment resInstallment(int number, BigDecimal amount) {
    ReservationInstallment ri = new ReservationInstallment();
    ri.setId(UUID.randomUUID());
    ri.setInstallmentNumber(number);
    ri.setAmount(amount);
    return ri;
  }

  private static Payment salePayment(
      UUID installmentId, BigDecimal amount, PaymentStatus status, String iso) {
    Payment p = new Payment();
    p.setId(UUID.randomUUID());
    p.setInstallmentId(installmentId);
    p.setAmount(amount);
    p.setStatus(status);
    p.setPaymentDate(Instant.parse(iso));
    p.setCreatedAt(Instant.parse(iso));
    return p;
  }

  private static ReservationPayment reservationPayment(
      UUID resInstallmentId, BigDecimal amount, PaymentStatus status, String iso) {
    ReservationPayment p = new ReservationPayment();
    p.setId(UUID.randomUUID());
    p.setReservationInstallmentId(resInstallmentId);
    p.setAmount(amount);
    p.setStatus(status);
    p.setPaymentDate(Instant.parse(iso));
    p.setCreatedAt(Instant.parse(iso));
    return p;
  }
}
