package br.com.financial.sale;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record InstallmentRequest(
    @NotNull(message = "Installment due date is required") LocalDate dueDate,
    @DecimalMin(value = "0.01", message = "Installment amount must be greater than zero")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Installment amount supports up to 2 decimal places")
        BigDecimal amount) {}
