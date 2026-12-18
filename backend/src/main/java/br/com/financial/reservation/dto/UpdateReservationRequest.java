package br.com.financial.reservation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateReservationRequest(
    LocalDate expectedDeliveryDate,
    @DecimalMin(value = "0.01", message = "Total amount must be greater than zero")
        @Digits(integer = 10, fraction = 2)
        BigDecimal totalAmount,
    @Size(max = 2000) String notes) {}
