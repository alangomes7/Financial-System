package br.com.financial.reservation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AddReservationInstallmentRequest(
    @NotNull(message = "Installment amount is required")
        @DecimalMin(value = "0.01", message = "Installment amount must be greater than zero")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amount,
    LocalDate dueDate,
    @Size(max = 180) String description,
    Boolean manualAmount) {

  public AddReservationInstallmentRequest(BigDecimal amount, LocalDate dueDate) {
    this(amount, dueDate, null, Boolean.TRUE);
  }
}
