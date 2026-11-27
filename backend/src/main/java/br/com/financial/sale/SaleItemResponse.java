package br.com.financial.sale;

import br.com.financial.product.ProductKind;
import java.time.Instant;
import java.util.UUID;

public record SaleItemResponse(
    UUID id,
    UUID productId,
    ProductKind kind,
    String code,
    String description,
    String unit,
    String quantity,
    String unitPrice,
    String grossAmount,
    String discount,
    String netAmount,
    Instant createdAt) {}
