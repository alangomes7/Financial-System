package br.com.financial.reservation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateReservationRequest(
    @NotNull(message = "Customer ID is required") UUID customerId,
    @NotEmpty(message = "Reservation must contain at least one bird or product")
        @Valid
        List<CreateReservationItemRequest> items,
    Instant reservationDate,
    LocalDate expectedDeliveryDate,
    @NotNull(message = "Agreed total amount is required")
        @DecimalMin(value = "0.01", message = "Total amount must be greater than zero")
        @Digits(integer = 10, fraction = 2)
        BigDecimal totalAmount,
    @Size(max = 2000) String notes) {}
