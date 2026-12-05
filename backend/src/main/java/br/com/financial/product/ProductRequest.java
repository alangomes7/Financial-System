package br.com.financial.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProductRequest(
    @NotBlank(message = "Name is required")
        @Size(max = 200, message = "Name must not exceed 200 characters")
        String name,
    @NotNull(message = "Quantity is required")
        @DecimalMin(value = "0", message = "Quantity must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Quantity supports up to 4 decimal places")
        BigDecimal quantity,
    @NotNull(message = "Price is required")
        @DecimalMin(value = "0", message = "Price must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Price supports up to 4 decimal places")
        BigDecimal price) {}
