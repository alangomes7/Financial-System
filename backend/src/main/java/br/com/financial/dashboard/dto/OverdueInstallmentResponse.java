package br.com.financial.dashboard.dto;

import br.com.financial.installment.entity.InstallmentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record OverdueInstallmentResponse(
    UUID installmentId,
    UUID saleId,
    Integer saleNumber,
    UUID customerId,
    String customerName,
    Integer installmentNumber,
    Integer totalInstallments,
    LocalDate dueDate,
    long daysOverdue,
    BigDecimal amount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus status) {

  public OverdueInstallmentResponse(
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
      InstallmentStatus status) {
    this(
        installmentId,
        saleId,
        null,
        customerId,
        customerName,
        installmentNumber,
        null,
        dueDate,
        daysOverdue,
        amount,
        paidAmount,
        outstandingBalance,
        status);
  }
}
