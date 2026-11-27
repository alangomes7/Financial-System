package br.com.financial.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentAllocationItemRequest(
    UUID receivableId,
    UUID payableId,
    @NotNull(message = "Allocation amount is required")
        @DecimalMin(value = "0.01", message = "Allocation amount must be greater than zero")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Allocation amount must have at most 2 decimal places")
        BigDecimal amount) {}
