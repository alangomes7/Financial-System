package br.com.financial.product;

import java.time.LocalDateTime;
import java.util.UUID;

public record ProductResponse(
    UUID id,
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
    boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {}
