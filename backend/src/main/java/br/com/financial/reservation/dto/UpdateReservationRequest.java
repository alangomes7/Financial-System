package br.com.financial.reservation.dto;

import br.com.financial.payment.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record UpdateReservationRequest(
    LocalDate expectedDeliveryDate,
    @DecimalMin(value = "0.01", message = "Total amount must be greater than zero")
        @Digits(integer = 10, fraction = 2)
        BigDecimal totalAmount,
    @Size(max = 2000) String notes,
    @DecimalMin(value = "0.00", message = "Down payment amount cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal downPaymentAmount,
    PaymentMethod downPaymentMethod,
    Instant downPaymentDate,
    @Size(max = 150) String downPaymentTransactionReference,
    @Size(max = 1000) String downPaymentNotes,
    @Valid UpdateReservationInstallmentScheduleRequest installmentSchedule) {

  public UpdateReservationRequest(
      LocalDate expectedDeliveryDate, BigDecimal totalAmount, String notes) {
    this(expectedDeliveryDate, totalAmount, notes, null, null, null, null, null, null);
  }
}
