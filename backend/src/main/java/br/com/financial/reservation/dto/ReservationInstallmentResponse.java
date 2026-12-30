package br.com.financial.reservation.dto;

import br.com.financial.installment.entity.InstallmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ReservationInstallmentResponse(
    UUID id,
    UUID reservationId,
    Integer reservationNumber,
    Integer installmentNumber,
    Integer totalInstallments,
    BigDecimal amount,
    BigDecimal originalAmount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus status,
    LocalDate dueDate,
    boolean manualAmount,
    String description,
    Instant createdAt,
    Instant updatedAt) {

  public ReservationInstallmentResponse(
      UUID id,
      UUID reservationId,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      BigDecimal amount,
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus status,
      LocalDate dueDate,
      boolean manualAmount,
      String description,
      Instant createdAt,
      Instant updatedAt) {
    this(
        id,
        reservationId,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        amount,
        amount,
        paidAmount,
        outstandingBalance,
        status,
        dueDate,
        manualAmount,
        description,
        createdAt,
        updatedAt);
  }

  public ReservationInstallmentResponse(
      UUID id,
      UUID reservationId,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      BigDecimal amount,
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus status,
      LocalDate dueDate,
      Instant createdAt,
      Instant updatedAt) {
    this(
        id,
        reservationId,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        amount,
        amount,
        paidAmount,
        outstandingBalance,
        status,
        dueDate,
        false,
        null,
        createdAt,
        updatedAt);
  }
}
