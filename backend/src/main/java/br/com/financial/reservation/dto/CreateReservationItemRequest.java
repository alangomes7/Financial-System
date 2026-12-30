package br.com.financial.reservation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record CreateReservationItemRequest(
    @NotNull(message = "Product ID is required") UUID productId,
    @NotNull(message = "Quantity is required") @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,
    @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal unitPrice,
    @DecimalMin(value = "0.00", message = "Final unit price cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal finalUnitPrice) {

  public CreateReservationItemRequest(UUID productId, Integer quantity, BigDecimal unitPrice) {
    this(productId, quantity, unitPrice, null);
  }

  public CreateReservationItemRequest(UUID productId, Integer quantity) {
    this(productId, quantity, null, null);
  }
}
