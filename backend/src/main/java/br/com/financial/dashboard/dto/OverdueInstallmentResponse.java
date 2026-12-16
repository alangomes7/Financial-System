package br.com.financial.dashboard.dto;

import br.com.financial.installment.entity.InstallmentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record OverdueInstallmentResponse(
    UUID installmentId,
    UUID saleId,
    UUID customerId,
    String customerName,
    Integer installmentNumber,
    LocalDate dueDate,
    long daysOverdue,
    BigDecimal amount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus status) {}
