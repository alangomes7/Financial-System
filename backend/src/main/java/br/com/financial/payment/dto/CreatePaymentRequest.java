package br.com.financial.payment.dto;

import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record CreatePaymentRequest(
    @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(
            integer = 10,
            fraction = 2,
            message = "Payment amount must have at most 2 decimal places")
        BigDecimal amount,
    @NotNull(message = "Payment method is required") PaymentMethod paymentMethod,
    Instant paymentDate,
    @Size(max = 150) String transactionReference,
    @Size(max = 2000) String notes,
    PaymentAllocationStrategy allocationStrategy,
    RemainingBalanceStrategy remainingBalanceStrategy) {

  public CreatePaymentRequest(
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      String transactionReference,
      String notes) {
    this(amount, paymentMethod, paymentDate, transactionReference, notes, null, null);
  }
}
