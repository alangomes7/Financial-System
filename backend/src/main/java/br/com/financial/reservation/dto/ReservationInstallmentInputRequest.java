package br.com.financial.reservation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ReservationInstallmentInputRequest(
    UUID id,
    @DecimalMin(value = "0.00", message = "Installment amount cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amount,
    Boolean manualAmount,
    LocalDate dueDate,
    @Size(max = 180) String description) {

  public ReservationInstallmentInputRequest(
      BigDecimal amount, Boolean manualAmount, LocalDate dueDate, String description) {
    this(null, amount, manualAmount, dueDate, description);
  }
}
