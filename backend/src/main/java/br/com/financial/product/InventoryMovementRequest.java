package br.com.financial.product;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record InventoryMovementRequest(
    @NotNull(message = "Quantity change is required")
        @Digits(integer = 15, fraction = 4, message = "Quantity supports up to 4 decimal places")
        BigDecimal quantityDelta,
    @NotBlank(message = "Reason is required")
        @Size(max = 500, message = "Reason must not exceed 500 characters")
        String reason) {}
