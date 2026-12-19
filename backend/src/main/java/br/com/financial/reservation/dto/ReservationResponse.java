package br.com.financial.reservation.dto;

import br.com.financial.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReservationResponse(
    UUID id,
    Integer reservationNumber,
    UUID customerId,
    String customerName,
    String customerCpf,
    String customerPhoto,
    Instant reservationDate,
    LocalDate expectedDeliveryDate,
    BigDecimal totalAmount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    BigDecimal paymentCompletionPercentage,
    int confirmedPaymentsCount,
    ReservationStatus status,
    String notes,
    Instant deliveredAt,
    Instant cancelledAt,
    Instant createdAt,
    Instant updatedAt,
    List<ReservationItemResponse> items,
    List<ReservationInstallmentResponse> installments,
    List<ReservationPaymentResponse> payments) {

  public ReservationResponse(
      UUID id,
      UUID customerId,
      String customerName,
      String customerCpf,
      String customerPhoto,
      Instant reservationDate,
      LocalDate expectedDeliveryDate,
      BigDecimal totalAmount,
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      BigDecimal paymentCompletionPercentage,
      int confirmedPaymentsCount,
      ReservationStatus status,
      String notes,
      Instant deliveredAt,
      Instant cancelledAt,
      Instant createdAt,
      Instant updatedAt,
      List<ReservationItemResponse> items,
      List<ReservationPaymentResponse> payments) {
    this(
        id,
        null,
        customerId,
        customerName,
        customerCpf,
        customerPhoto,
        reservationDate,
        expectedDeliveryDate,
        totalAmount,
        paidAmount,
        outstandingBalance,
        paymentCompletionPercentage,
        confirmedPaymentsCount,
        status,
        notes,
        deliveredAt,
        cancelledAt,
        createdAt,
        updatedAt,
        items,
        List.of(),
        payments);
  }
}
