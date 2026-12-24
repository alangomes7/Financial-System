package br.com.financial.inventory.dto;

import br.com.financial.inventory.entity.StockMovementType;
import java.time.Instant;
import java.util.UUID;

public record StockMovementResponse(
    UUID id,
    UUID productId,
    UUID reservationId,
    StockMovementType movementType,
    Integer quantityChange,
    Integer previousQuantity,
    Integer newQuantity,
    String reason,
    Instant createdAt) {}
