package br.com.financial.expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AccountPayableResponse(
    UUID id,
    UUID expenseId,
    String expenseDescription,
    UUID categoryId,
    String categoryName,
    UUID supplierId,
    String supplierName,
    int installmentNumber,
    int installmentCount,
    BigDecimal originalAmount,
    BigDecimal allocatedAmount,
    BigDecimal outstandingAmount,
    LocalDate dueDate,
    PayableStatus persistedStatus,
    PayableStatus status,
    boolean overdue,
    String cancellationReason,
    Instant cancelledAt,
    UUID cancelledBy,
    List<PayablePaymentAllocationResponse> paymentHistory,
    Instant createdAt,
    Instant updatedAt) {}
