package br.com.financial.sale.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record CreateSaleItemRequest(
    @NotNull(message = "Product ID is required") UUID productId,
    @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,
    @DecimalMin(value = "0.00", message = "Unit price must be zero or positive")
        @Digits(
            integer = 10,
            fraction = 2,
            message = "Unit price must have at most 2 decimal places")
        BigDecimal unitPrice) {

  public CreateSaleItemRequest(UUID productId, Integer quantity) {
    this(productId, quantity, null);
  }
}
