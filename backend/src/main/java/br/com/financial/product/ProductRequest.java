package br.com.financial.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProductRequest(
    @NotNull(message = "Item type is required") ProductKind kind,
    @Size(max = 100, message = "Code must not exceed 100 characters") String code,
    @NotBlank(message = "Description is required")
        @Size(max = 2000, message = "Description must not exceed 2000 characters")
        String description,
    @Size(max = 20, message = "NCM must not exceed 20 characters") String ncm,
    @Size(max = 10, message = "CST/CSOSN must not exceed 10 characters") String cstCsosn,
    @Size(max = 10, message = "CFOP must not exceed 10 characters") String cfop,
    @Size(max = 20, message = "Unit must not exceed 20 characters") String unit,
    @DecimalMin(value = "0", message = "Quantity must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Quantity supports up to 4 decimal places")
        BigDecimal quantity,
    @DecimalMin(value = "0", message = "Unit price must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Unit price supports up to 4 decimal places")
        BigDecimal unitPrice,
    @DecimalMin(value = "0", message = "Total price must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Total price supports up to 4 decimal places")
        BigDecimal totalPrice,
    @DecimalMin(value = "0", message = "Discount must not be negative")
        @Digits(integer = 15, fraction = 4, message = "Discount supports up to 4 decimal places")
        BigDecimal discount,
    @DecimalMin(value = "0", message = "ICMS base must not be negative")
        @Digits(integer = 15, fraction = 4, message = "ICMS base supports up to 4 decimal places")
        BigDecimal icmsBase,
    @DecimalMin(value = "0", message = "ICMS value must not be negative")
        @Digits(integer = 15, fraction = 4, message = "ICMS value supports up to 4 decimal places")
        BigDecimal icmsValue,
    @DecimalMin(value = "0", message = "IPI value must not be negative")
        @Digits(integer = 15, fraction = 4, message = "IPI value supports up to 4 decimal places")
        BigDecimal ipiValue,
    @DecimalMin(value = "0", message = "ISSQN base must not be negative")
        @Digits(integer = 15, fraction = 4, message = "ISSQN base supports up to 4 decimal places")
        BigDecimal issqnBase,
    @DecimalMin(value = "0", message = "ISSQN value must not be negative")
        @Digits(integer = 15, fraction = 4, message = "ISSQN value supports up to 4 decimal places")
        BigDecimal issqnValue) {}
