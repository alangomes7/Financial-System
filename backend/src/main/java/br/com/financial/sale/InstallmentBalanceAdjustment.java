package br.com.financial.sale;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record InstallmentBalanceAdjustment(
    @Min(value = 1, message = "Installment number must be positive") int installmentNumber,
    @NotNull(message = "Outstanding installment amount is required")
        @DecimalMin(value = "0.01", message = "Outstanding installment amount must be positive")
        @Digits(integer = 17, fraction = 2, message = "Amount supports up to 2 decimal places")
        BigDecimal outstandingAmount) {}
