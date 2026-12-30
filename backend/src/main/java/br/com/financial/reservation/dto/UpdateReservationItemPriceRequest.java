package br.com.financial.reservation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record UpdateReservationItemPriceRequest(
    @NotNull(message = "Reservation item ID is required") UUID id,
    @NotNull(message = "Final unit price is required")
        @DecimalMin(value = "0.00", message = "Final unit price cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal finalUnitPrice) {}
