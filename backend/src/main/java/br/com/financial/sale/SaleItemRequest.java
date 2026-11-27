package br.com.financial.sale;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record SaleItemRequest(
    @NotNull(message = "Product or service is required") UUID productId,
    @NotNull(message = "Quantity is required")
        @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero")
        @Digits(integer = 15, fraction = 4, message = "Quantity supports up to 4 decimal places")
        BigDecimal quantity,
    @DecimalMin(value = "0", message = "Unit price must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Unit price supports up to 4 decimal places")
        BigDecimal unitPrice,
    @DecimalMin(value = "0", message = "Discount must not be negative")
        @Digits(integer = 17, fraction = 2, message = "Discount supports up to 2 decimal places")
        BigDecimal discount) {}
