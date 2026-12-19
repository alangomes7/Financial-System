package br.com.financial.reservation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
    @Size(max = 2000) String notes,
    @Min(value = 1, message = "Installment count must be at least 1")
        @Max(value = 120, message = "Installment count cannot exceed 120")
        Integer installmentCount,
    LocalDate firstDueDate,
    @Min(value = 1, message = "Payment day must be between 1 and 28")
        @Max(value = 28, message = "Payment day must be between 1 and 28")
        Integer paymentDay) {

  public CreateReservationRequest(
      UUID customerId,
      List<CreateReservationItemRequest> items,
      Instant reservationDate,
      LocalDate expectedDeliveryDate,
      BigDecimal totalAmount,
      String notes) {
    this(
        customerId,
        items,
        reservationDate,
        expectedDeliveryDate,
        totalAmount,
        notes,
        null,
        null,
        null);
  }
}
