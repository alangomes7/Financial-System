package br.com.financial.reservation.dto;

import br.com.financial.payment.dto.PaymentAllocationItemResponse;
import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.reservation.entity.ReservationOrigin;
import br.com.financial.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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
    Instant createdAt,
    ReservationStatus reservationStatus,
    ReservationOrigin reservationOrigin,
    PaymentAllocationStrategy allocationStrategy,
    RemainingBalanceStrategy remainingBalanceStrategy,
    List<PaymentAllocationItemResponse> allocations,
    boolean downPayment) {

  public ReservationPaymentResponse(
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
      Instant createdAt,
      ReservationStatus reservationStatus,
      ReservationOrigin reservationOrigin,
      PaymentAllocationStrategy allocationStrategy,
      RemainingBalanceStrategy remainingBalanceStrategy,
      List<PaymentAllocationItemResponse> allocations) {
    this(
        id,
        reservationId,
        reservationNumber,
        reservationInstallmentId,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        reservationStatus,
        reservationOrigin,
        allocationStrategy,
        remainingBalanceStrategy,
        allocations,
        false);
  }

  public ReservationPaymentResponse(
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
      Instant createdAt,
      ReservationStatus reservationStatus,
      ReservationOrigin reservationOrigin) {
    this(
        id,
        reservationId,
        reservationNumber,
        reservationInstallmentId,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        reservationStatus,
        reservationOrigin,
        null,
        null,
        List.of());
  }

  public ReservationPaymentResponse(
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
    this(
        id,
        reservationId,
        reservationNumber,
        reservationInstallmentId,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        null,
        null,
        null,
        null,
        List.of());
  }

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
        createdAt,
        null,
        null,
        null,
        null,
        List.of());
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
        createdAt,
        null,
        null,
        null,
        null,
        List.of());
  }
}
