package br.com.financial.sale;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AccountReceivableResponse(
    UUID id,
    UUID saleId,
    UUID customerId,
    String customerName,
    String customerCpf,
    String customerPhone,
    int installmentNumber,
    int installmentCount,
    String originalAmount,
    String allocatedAmount,
    String outstandingAmount,
    LocalDate dueDate,
    ReceivableStatus persistedStatus,
    ReceivableStatus status,
    boolean overdue,
    String cancellationReason,
    Instant cancelledAt,
    UUID cancelledBy,
    WriteOffResponse writeOff,
    List<PaymentAllocationResponse> paymentHistory,
    Instant createdAt,
    Instant updatedAt) {}
