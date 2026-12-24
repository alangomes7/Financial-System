package br.com.financial.payment;

import static org.assertj.core.api.Assertions.assertThat;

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
  void shouldComputeReservationPaymentSequencesForFlexibleAndInstallmentPlans() {
    Reservation flex = new Reservation();
    flex.setId(UUID.randomUUID());
    flex.setTotalAmount(new BigDecimal("500.00"));
    flex.setStatus(ReservationStatus.CONFIRMED);

    ReservationPayment fp1 =
        reservationPayment(
            null, new BigDecimal("150.00"), PaymentStatus.CONFIRMED, "2026-04-01T10:00:00Z");
    ReservationPayment fp2 =
        reservationPayment(
            null, new BigDecimal("200.00"), PaymentStatus.CONFIRMED, "2026-04-10T10:00:00Z");
    Map<UUID, PaymentPosition> flexPartial =
        PaymentSequenceCalculator.computeForReservation(flex, List.of(), List.of(fp2, fp1));
    assertThat(flexPartial.get(fp1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(flexPartial.get(fp2.getId())).isEqualTo(new PaymentPosition(2, 3));

    flex.setStatus(ReservationStatus.SALLE);
    ReservationPayment fp3 =
        reservationPayment(
            null, new BigDecimal("150.00"), PaymentStatus.CONFIRMED, "2026-04-20T10:00:00Z");
    Map<UUID, PaymentPosition> flexFull =
        PaymentSequenceCalculator.computeForReservation(flex, List.of(), List.of(fp3, fp1, fp2));
    assertThat(flexFull.get(fp1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(flexFull.get(fp2.getId())).isEqualTo(new PaymentPosition(2, 3));
    assertThat(flexFull.get(fp3.getId())).isEqualTo(new PaymentPosition(3, 3));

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
    res.setStatus(ReservationStatus.CONFIRMED);

    ReservationInstallment ri1 = resInstallment(1, new BigDecimal("500.00"));
    ReservationInstallment ri2 = resInstallment(2, new BigDecimal("500.00"));

    ReservationPayment p1 =
        reservationPayment(
            ri1.getId(), new BigDecimal("200.00"), PaymentStatus.CONFIRMED, "2026-05-01T10:00:00Z");
    ReservationPayment pCancelled =
        reservationPayment(
            ri1.getId(), new BigDecimal("100.00"), PaymentStatus.CANCELLED, "2026-05-03T10:00:00Z");
    ReservationPayment p2 =
        reservationPayment(
            ri1.getId(), new BigDecimal("300.00"), PaymentStatus.CONFIRMED, "2026-05-05T10:00:00Z");

    Map<UUID, PaymentPosition> positions =
        PaymentSequenceCalculator.computeForReservation(
            res, List.of(ri1, ri2), List.of(p2, pCancelled, p1));
    assertThat(positions.get(p1.getId())).isEqualTo(new PaymentPosition(1, 3));
    assertThat(positions.get(p2.getId())).isEqualTo(new PaymentPosition(2, 3));
    assertThat(positions).doesNotContainKey(pCancelled.getId());
  }

  private static ReservationInstallment resInstallment(int number, BigDecimal amount) {
    ReservationInstallment ri = new ReservationInstallment();
    ri.setId(UUID.randomUUID());
    ri.setInstallmentNumber(number);
    ri.setAmount(amount);
    return ri;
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
