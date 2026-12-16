package br.com.financial.inventory.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StockValidationItemRequest(
    @NotNull(message = "Product ID is required") UUID productId,
    @NotNull(message = "Requested quantity is required")
        @Min(value = 1, message = "Requested quantity must be at least 1")
        Integer requestedQuantity) {}
