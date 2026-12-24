package br.com.financial.installment.dto;

import br.com.financial.installment.entity.InstallmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InstallmentResponse(
    UUID id,
    UUID saleId,
    Integer saleNumber,
    Integer installmentNumber,
    Integer totalInstallments,
    BigDecimal amount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus status,
    boolean overdue,
    LocalDate dueDate,
    boolean manualAmount,
    String description,
    Instant createdAt,
    Instant updatedAt) {

  public InstallmentResponse(
      UUID id,
      UUID saleId,
      Integer saleNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      BigDecimal amount,
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      InstallmentStatus status,
      boolean overdue,
      LocalDate dueDate,
      Instant createdAt,
      Instant updatedAt) {
    this(
        id,
        saleId,
        saleNumber,
        installmentNumber,
        totalInstallments,
        amount,
        paidAmount,
        outstandingBalance,
        status,
        overdue,
        dueDate,
        false,
        null,
        createdAt,
        updatedAt);
  }

  public InstallmentResponse(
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
      Instant updatedAt) {
    this(
        id,
        saleId,
        null,
        installmentNumber,
        null,
        amount,
        paidAmount,
        outstandingBalance,
        status,
        overdue,
        dueDate,
        false,
        null,
        createdAt,
        updatedAt);
  }
}
