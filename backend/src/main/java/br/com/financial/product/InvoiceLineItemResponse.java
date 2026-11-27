package br.com.financial.product;

import java.time.Instant;
import java.util.UUID;

public record InvoiceLineItemResponse(
    UUID id,
    UUID productId,
    ProductKind kind,
    String code,
    String description,
    String ncm,
    String cstCsosn,
    String cfop,
    String unit,
    String quantity,
    String unitPrice,
    String totalPrice,
    String discount,
    String icmsBase,
    String icmsValue,
    String ipiValue,
    String issqnBase,
    String issqnValue,
    UUID actorId,
    Instant importedAt) {}
