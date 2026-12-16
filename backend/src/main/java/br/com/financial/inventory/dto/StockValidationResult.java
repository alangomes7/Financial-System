package br.com.financial.inventory.dto;

import java.util.UUID;

public record StockValidationResult(
    UUID productId,
    String productName,
    Integer availableQuantity,
    Integer requestedQuantity,
    boolean sufficient) {}
