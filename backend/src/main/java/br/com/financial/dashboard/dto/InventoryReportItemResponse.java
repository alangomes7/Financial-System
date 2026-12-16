package br.com.financial.dashboard.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record InventoryReportItemResponse(
    UUID productId,
    String name,
    Integer quantity,
    BigDecimal unitPrice,
    BigDecimal totalValue,
    String stockStatus) {}
