package br.com.financial.payment.service;

import br.com.financial.installment.entity.Installment;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PaymentSequenceCalculator {

  public record PaymentPosition(int paymentNumber, int expectedPayments) {}

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private static final Comparator<Payment> SALE_PAYMENT_ORDER =
      Comparator.comparing(
              Payment::getPaymentDate, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(Payment::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(Payment::getId, Comparator.nullsLast(Comparator.naturalOrder()));

  private static final Comparator<ReservationPayment> RESERVATION_PAYMENT_ORDER =
      Comparator.comparing(
              ReservationPayment::getPaymentDate, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(
              ReservationPayment::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(ReservationPayment::getId, Comparator.nullsLast(Comparator.naturalOrder()));

  private PaymentSequenceCalculator() {}

  public static Map<UUID, PaymentPosition> computeForSale(
      List<Installment> saleInstallments, List<Payment> allSalePayments) {
    if (allSalePayments == null || allSalePayments.isEmpty()) {
      return Map.of();
    }
    List<Payment> confirmed =
        allSalePayments.stream()
            .filter(p -> p.getStatus() == PaymentStatus.CONFIRMED)
            .sorted(SALE_PAYMENT_ORDER)
            .toList();
    int c = confirmed.size();
    if (c == 0) {
      return Map.of();
    }

    Map<UUID, BigDecimal> paidByInst = new HashMap<>();
    BigDecimal totalPaid = ZERO;
    for (Payment p : confirmed) {
      BigDecimal amt = p.getAmount() != null ? p.getAmount() : BigDecimal.ZERO;
      totalPaid = totalPaid.add(amt);
      if (p.getInstallmentId() != null) {
        paidByInst.merge(p.getInstallmentId(), amt, BigDecimal::add);
      }
    }

    int k = saleInstallments != null ? saleInstallments.size() : 0;
    BigDecimal saleInstallmentsTotal = ZERO;
    int unpaidCount = 0;
    if (saleInstallments != null) {
      for (Installment inst : saleInstallments) {
        BigDecimal instAmt = inst.getAmount() != null ? inst.getAmount() : BigDecimal.ZERO;
        saleInstallmentsTotal = saleInstallmentsTotal.add(instAmt);
        BigDecimal paidForInst = paidByInst.getOrDefault(inst.getId(), ZERO);
        if (instAmt.subtract(paidForInst).setScale(2, RoundingMode.HALF_UP).compareTo(ZERO) > 0) {
          unpaidCount++;
        }
      }
    }

    int expectedPayments;
    if (saleInstallments != null
        && !saleInstallments.isEmpty()
        && saleInstallmentsTotal.subtract(totalPaid).setScale(2, RoundingMode.HALF_UP).compareTo(ZERO)
            <= 0) {
      expectedPayments = c;
    } else {
      expectedPayments = Math.max(1, Math.max(k, c + unpaidCount));
    }

    Map<UUID, PaymentPosition> result = new LinkedHashMap<>(c);
    for (int i = 0; i < c; i++) {
      result.put(confirmed.get(i).getId(), new PaymentPosition(i + 1, expectedPayments));
    }
    return result;
  }

  public static Map<UUID, PaymentPosition> computeForReservation(
      Reservation reservation,
      List<ReservationInstallment> installments,
      List<ReservationPayment> allPayments) {
    if (allPayments == null || allPayments.isEmpty()) {
      return Map.of();
    }
    List<ReservationPayment> confirmed =
        allPayments.stream()
            .filter(p -> p.getStatus() == PaymentStatus.CONFIRMED)
            .sorted(RESERVATION_PAYMENT_ORDER)
            .toList();
    int c = confirmed.size();
    if (c == 0) {
      return Map.of();
    }

    Map<UUID, BigDecimal> paidByInst = new HashMap<>();
    BigDecimal totalPaid = ZERO;
    for (ReservationPayment p : confirmed) {
      BigDecimal amt = p.getAmount() != null ? p.getAmount() : BigDecimal.ZERO;
      totalPaid = totalPaid.add(amt);
      if (p.getReservationInstallmentId() != null) {
        paidByInst.merge(p.getReservationInstallmentId(), amt, BigDecimal::add);
      }
    }

    BigDecimal totalAmount =
        reservation != null && reservation.getTotalAmount() != null
            ? reservation.getTotalAmount()
            : ZERO;
    BigDecimal outstanding =
        totalAmount.subtract(totalPaid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    ReservationStatus status = reservation != null ? reservation.getStatus() : null;

    int expectedPayments;
    if (outstanding.compareTo(ZERO) <= 0
        || status == ReservationStatus.FULLY_PAID
        || status == ReservationStatus.DELIVERED) {
      expectedPayments = c;
    } else if (status == ReservationStatus.CANCELLED) {
      int instCount = installments != null ? installments.size() : 0;
      expectedPayments = Math.max(c, instCount);
    } else if (installments != null && !installments.isEmpty()) {
      int unpaidCount = 0;
      for (ReservationInstallment inst : installments) {
        BigDecimal instAmt = inst.getAmount() != null ? inst.getAmount() : BigDecimal.ZERO;
        BigDecimal paidForInst = paidByInst.getOrDefault(inst.getId(), ZERO);
        if (instAmt.subtract(paidForInst).setScale(2, RoundingMode.HALF_UP).compareTo(ZERO) > 0) {
          unpaidCount++;
        }
      }
      if (unpaidCount == 0) {
        unpaidCount = 1;
      }
      expectedPayments = Math.max(installments.size(), c + unpaidCount);
    } else {
      expectedPayments = c + 1;
    }

    Map<UUID, PaymentPosition> result = new LinkedHashMap<>(c);
    for (int i = 0; i < c; i++) {
      result.put(confirmed.get(i).getId(), new PaymentPosition(i + 1, expectedPayments));
    }
    return result;
  }
}
