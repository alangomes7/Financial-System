package br.com.financial.inventory.dto;

import br.com.financial.inventory.entity.StockMovementType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateStockMovementRequest(
    @NotNull(message = "Product ID is required") UUID productId,
    @NotNull(message = "Movement type is required") StockMovementType movementType,
    @NotNull(message = "Quantity change is required") Integer quantityChange,
    @Size(max = 255) String reason) {}
