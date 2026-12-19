package br.com.financial.reservation.dto;

import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ReservationPaymentResponse(
    UUID id,
    UUID reservationId,
    Integer reservationNumber,
    UUID reservationInstallmentId,
    Integer installmentNumber,
    Integer totalInstallments,
    Integer paymentNumber,
    Integer expectedPayments,
    BigDecimal amount,
    PaymentMethod paymentMethod,
    Instant paymentDate,
    PaymentStatus status,
    String transactionReference,
    String notes,
    Instant createdAt) {

  public ReservationPaymentResponse(
      UUID id,
      UUID reservationId,
      Integer reservationNumber,
      UUID reservationInstallmentId,
      Integer installmentNumber,
      Integer totalInstallments,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      PaymentStatus status,
      String transactionReference,
      String notes,
      Instant createdAt) {
    this(
        id,
        reservationId,
        reservationNumber,
        reservationInstallmentId,
        installmentNumber,
        totalInstallments,
        null,
        null,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt);
  }

  public ReservationPaymentResponse(
      UUID id,
      UUID reservationId,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      PaymentStatus status,
      String transactionReference,
      String notes,
      Instant createdAt) {
    this(
        id,
        reservationId,
        null,
        null,
        null,
        null,
        null,
        null,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt);
  }
}
