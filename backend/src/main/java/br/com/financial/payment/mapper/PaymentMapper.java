package br.com.financial.payment.mapper;

import br.com.financial.payment.dto.PaymentAllocationItemResponse;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.reservation.entity.ReservationPayment;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

  public PaymentResponse toResponse(ReservationPayment payment) {
    return toResponse(payment, payment.getReservationId(), null, null, null, null, null, List.of());
  }

  public PaymentResponse toResponse(
      ReservationPayment payment,
      UUID reservationId,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments) {
    return toResponse(
        payment,
        reservationId,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        null,
        null,
        List.of());
  }

  public PaymentResponse toResponse(
      ReservationPayment payment,
      UUID reservationId,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments) {
    return toResponse(
        payment,
        reservationId,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        List.of());
  }

  public PaymentResponse toResponse(
      ReservationPayment payment,
      UUID reservationId,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments,
      List<PaymentAllocationItemResponse> allocations) {
    return new PaymentResponse(
        payment.getId(),
        payment.getReservationInstallmentId(),
        reservationId,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        payment.getAmount(),
        payment.getPaymentMethod(),
        payment.getPaymentDate(),
        payment.getStatus(),
        payment.getTransactionReference(),
        payment.getNotes(),
        payment.getCreatedAt(),
        payment.getAllocationStrategy(),
        payment.getRemainingBalanceStrategy(),
        allocations != null ? allocations : List.of(),
        payment.isDownPayment());
  }
}
