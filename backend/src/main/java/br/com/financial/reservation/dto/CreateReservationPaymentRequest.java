package br.com.financial.reservation.dto;

import br.com.financial.payment.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateReservationPaymentRequest(
    @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amount,
    @NotNull(message = "Payment method is required") PaymentMethod paymentMethod,
    Instant paymentDate,
    @Size(max = 150) String transactionReference,
    @Size(max = 1000) String notes,
    UUID reservationInstallmentId,
    Boolean carryForwardUnderpayment) {

  public CreateReservationPaymentRequest(
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      String transactionReference,
      String notes) {
    this(amount, paymentMethod, paymentDate, transactionReference, notes, null, Boolean.FALSE);
  }

  public CreateReservationPaymentRequest(
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      String transactionReference,
      String notes,
      UUID reservationInstallmentId) {
    this(
        amount,
        paymentMethod,
        paymentDate,
        transactionReference,
        notes,
        reservationInstallmentId,
        Boolean.FALSE);
  }
}
