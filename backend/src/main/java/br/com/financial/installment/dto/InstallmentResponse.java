package br.com.financial.installment.dto;

import br.com.financial.installment.entity.InstallmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InstallmentResponse(
    UUID id,
    UUID saleId,
    Integer installmentNumber,
    BigDecimal amount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus status,
    boolean overdue,
    LocalDate dueDate,
    Instant createdAt,
    Instant updatedAt) {}
