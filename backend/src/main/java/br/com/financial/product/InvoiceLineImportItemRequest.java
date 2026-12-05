package br.com.financial.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Fiscal data attached to an imported invoice line, separate from the product record. */
public record InvoiceLineImportItemRequest(
    @NotNull ProductKind kind,
    @Size(max = 100) String code,
    @NotBlank @Size(max = 2000) String description,
    @Size(max = 20) String ncm,
    @Size(max = 10) String cstCsosn,
    @Size(max = 10) String cfop,
    @Size(max = 20) String unit,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal quantity,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal unitPrice,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal totalPrice,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal discount,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal icmsBase,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal icmsValue,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal ipiValue,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal issqnBase,
    @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal issqnValue) {}
