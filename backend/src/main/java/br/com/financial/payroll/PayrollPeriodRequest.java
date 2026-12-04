package br.com.financial.payroll;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PayrollPeriodRequest(
    @NotNull UUID recipientId,
    @NotNull LocalDate periodStart,
    @NotNull LocalDate periodEnd,
    LocalDate paymentDate,
    @NotNull @DecimalMin("0.00") BigDecimal grossAmount,
    @NotNull @DecimalMin("0.00") BigDecimal additionsAmount,
    @NotNull @DecimalMin("0.00") BigDecimal deductionsAmount,
    String description) {}
