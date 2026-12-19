package br.com.financial.product.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
    UUID id,
    String name,
    Integer quantity,
    BigDecimal price,
    boolean active,
    Instant deletedAt,
    boolean hasHistoricalRecords,
    Instant createdAt,
    Instant updatedAt) {}
