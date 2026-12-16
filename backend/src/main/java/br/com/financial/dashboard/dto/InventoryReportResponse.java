package br.com.financial.dashboard.dto;

import java.math.BigDecimal;
import java.util.List;

public record InventoryReportResponse(
    long totalProducts,
    long totalUnitsInStock,
    BigDecimal totalInventoryValue,
    long outOfStockCount,
    long lowStockCount,
    int lowStockThreshold,
    List<InventoryReportItemResponse> products) {}
