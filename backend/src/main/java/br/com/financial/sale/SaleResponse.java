package br.com.financial.sale;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SaleResponse(
    UUID id,
    UUID customerId,
    String customerName,
    String customerCpf,
    String customerPhone,
    LocalDate saleDate,
    SaleStatus persistedStatus,
    SaleStatus status,
    String subtotalAmount,
    String itemDiscountTotal,
    String saleDiscount,
    String additionalCharges,
    String totalAmount,
    String allocatedAmount,
    String outstandingAmount,
    String notes,
    String cancellationReason,
    Instant cancelledAt,
    UUID cancelledBy,
    List<SaleItemResponse> items,
    List<InstallmentScheduleResponse> installmentSchedule,
    List<AccountReceivableResponse> receivables,
    Instant createdAt,
    Instant updatedAt) {}
