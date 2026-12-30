package br.com.financial.payment.dto;

import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaymentResponse(
    UUID id,
    UUID installmentId,
    UUID saleId,
    Integer saleNumber,
    Integer installmentNumber,
    Integer totalInstallments,
    Integer paymentNumber,
    Integer expectedPayments,
    BigDecimal amount,
    PaymentMethod paymentMethod,
    Instant paymentDate,
    PaymentStatus status,
    String transactionReference,
    String notes,
    Instant createdAt,
    PaymentAllocationStrategy allocationStrategy,
    RemainingBalanceStrategy remainingBalanceStrategy,
    List<PaymentAllocationItemResponse> allocations,
    boolean downPayment) {

  public PaymentResponse(
      UUID id,
      UUID installmentId,
      UUID saleId,
      Integer saleNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      PaymentStatus status,
      String transactionReference,
      String notes,
      Instant createdAt,
      PaymentAllocationStrategy allocationStrategy,
      RemainingBalanceStrategy remainingBalanceStrategy,
      List<PaymentAllocationItemResponse> allocations) {
    this(
        id,
        installmentId,
        saleId,
        saleNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        allocationStrategy,
        remainingBalanceStrategy,
        allocations,
        false);
  }

  public PaymentResponse(
      UUID id,
      UUID installmentId,
      UUID saleId,
      Integer saleNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      PaymentStatus status,
      String transactionReference,
      String notes,
      Instant createdAt) {
    this(
        id,
        installmentId,
        saleId,
        saleNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        null,
        null,
        List.of());
  }

  public PaymentResponse(
      UUID id,
      UUID installmentId,
      UUID saleId,
      Integer saleNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      PaymentStatus status,
      String transactionReference,
      String notes,
      Instant createdAt) {
    this(
        id,
        installmentId,
        saleId,
        saleNumber,
        installmentNumber,
        totalInstallments,
        null,
        null,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        null,
        null,
        List.of());
  }

  public PaymentResponse(
      UUID id,
      UUID installmentId,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      PaymentStatus status,
      String transactionReference,
      String notes,
      Instant createdAt) {
    this(
        id,
        installmentId,
        null,
        null,
        null,
        null,
        null,
        null,
        amount,
        paymentMethod,
        paymentDate,
        status,
        transactionReference,
        notes,
        createdAt,
        null,
        null,
        List.of());
  }
}
