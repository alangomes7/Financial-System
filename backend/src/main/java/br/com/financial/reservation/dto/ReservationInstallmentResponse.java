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
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus status,
    LocalDate dueDate,
    Instant createdAt,
    Instant updatedAt) {}
