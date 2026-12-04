package br.com.financial.payroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PayrollPeriodResponse(
    UUID id,
    UUID recipientId,
    String recipientName,
    LocalDate periodStart,
    LocalDate periodEnd,
    LocalDate paymentDate,
    PayrollPeriodStatus status,
    BigDecimal grossAmount,
    BigDecimal additionsAmount,
    BigDecimal deductionsAmount,
    BigDecimal netAmount,
    String description) {
  public static PayrollPeriodResponse from(PayrollPeriodModel p) {
    return new PayrollPeriodResponse(
        p.getId(),
        p.getRecipient().getId(),
        p.getRecipient().getName(),
        p.getPeriodStart(),
        p.getPeriodEnd(),
        p.getPaymentDate(),
        p.getStatus(),
        p.getGrossAmount(),
        p.getAdditionsAmount(),
        p.getDeductionsAmount(),
        p.getNetAmount(),
        p.getDescription());
  }
}
