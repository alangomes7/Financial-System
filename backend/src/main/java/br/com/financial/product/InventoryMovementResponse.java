package br.com.financial.product;

import java.time.Instant;
import java.util.UUID;

public record InventoryMovementResponse(
    UUID id,
    UUID productId,
    String quantityDelta,
    String reason,
    UUID actorId,
    Instant occurredAt) {}
