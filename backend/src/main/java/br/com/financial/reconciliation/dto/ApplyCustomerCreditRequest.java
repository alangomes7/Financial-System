package br.com.financial.reconciliation.dto;

import br.com.financial.reconciliation.entity.FinancialSourceType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record ApplyCustomerCreditRequest(
    @NotNull(message = "Target type is required") FinancialSourceType targetType,
    @NotNull(message = "Target id is required") UUID targetId,
    UUID targetInstallmentId,
    @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amount,
    @Size(max = 1000) String notes) {}
