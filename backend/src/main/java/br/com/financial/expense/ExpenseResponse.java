package br.com.financial.expense;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ExpenseResponse(
    UUID id,
    UUID categoryId,
    String categoryName,
    UUID supplierId,
    String supplierName,
    String description,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAmount,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal allocatedAmount,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal outstandingAmount,
    LocalDate issueDate,
    LocalDate dueDate,
    boolean recurring,
    RecurrenceInterval recurrenceInterval,
    Integer recurrenceOccurrences,
    ExpenseStatus status,
    String notes,
    String cancellationReason,
    Instant cancelledAt,
    UUID cancelledBy,
    List<AccountPayableResponse> payables,
    List<ExpenseAttachmentResponse> attachments,
    Instant createdAt,
    Instant updatedAt) {}
