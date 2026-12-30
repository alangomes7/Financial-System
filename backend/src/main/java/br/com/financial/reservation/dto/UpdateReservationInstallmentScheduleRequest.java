package br.com.financial.reservation.dto;

import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record UpdateReservationInstallmentScheduleRequest(
    InstallmentConfigurationMode mode,
    @Min(value = 1, message = "Installment count must be at least 1")
        @Max(value = 120, message = "Installment count cannot exceed 120")
        Integer installmentCount,
    LocalDate firstDueDate,
    @Min(value = 1, message = "Installment interval days must be at least 1")
        @Max(value = 365, message = "Installment interval days cannot exceed 365")
        Integer installmentIntervalDays,
    @Min(value = 1, message = "Payment day must be between 1 and 31")
        @Max(value = 31, message = "Payment day must be between 1 and 31")
        Integer paymentDay,
    @Valid List<ReservationInstallmentInputRequest> installments,
    @DecimalMin(value = "0.00", message = "Down payment amount cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal downPaymentAmount,
    PaymentMethod downPaymentMethod,
    Instant downPaymentDate,
    @Size(max = 150) String downPaymentTransactionReference,
    @Size(max = 1000) String downPaymentNotes) {

  public UpdateReservationInstallmentScheduleRequest(
      InstallmentConfigurationMode mode,
      Integer installmentCount,
      LocalDate firstDueDate,
      Integer installmentIntervalDays,
      Integer paymentDay,
      List<ReservationInstallmentInputRequest> installments) {
    this(
        mode,
        installmentCount,
        firstDueDate,
        installmentIntervalDays,
        paymentDay,
        installments,
        null,
        null,
        null,
        null,
        null);
  }
}
