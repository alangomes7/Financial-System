package br.com.financial.sale.dto;

import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.sale.entity.SaleFinancialStatus;
import br.com.financial.sale.entity.SaleStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SaleResponse(
    UUID id,
    Integer saleNumber,
    UUID customerId,
    Instant saleDate,
    BigDecimal totalAmount,
    BigDecimal discountAmount,
    Integer paymentDay,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    SaleFinancialStatus financialStatus,
    String notes,
    SaleStatus status,
    Instant cancelledAt,
    Instant createdAt,
    Instant updatedAt,
    List<SaleItemResponse> items,
    List<InstallmentResponse> installments) {

  public SaleResponse(
      UUID id,
      UUID customerId,
      Instant saleDate,
      BigDecimal totalAmount,
      BigDecimal discountAmount,
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      SaleFinancialStatus financialStatus,
      String notes,
      SaleStatus status,
      Instant cancelledAt,
      Instant createdAt,
      Instant updatedAt,
      List<SaleItemResponse> items,
      List<InstallmentResponse> installments) {
    this(
        id,
        null,
        customerId,
        saleDate,
        totalAmount,
        discountAmount,
        null,
        paidAmount,
        outstandingBalance,
        financialStatus,
        notes,
        status,
        cancelledAt,
        createdAt,
        updatedAt,
        items,
        installmentResponsesOrEmpty(installments));
  }

  private static List<InstallmentResponse> installmentResponsesOrEmpty(
      List<InstallmentResponse> installments) {
    return installments == null ? List.of() : installments;
  }
}
