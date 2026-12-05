package br.com.financial.product;

import java.time.LocalDateTime;
import java.util.UUID;

public record ProductResponse(
    UUID id,
    String name,
    String quantity,
    String price,
    boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {}
