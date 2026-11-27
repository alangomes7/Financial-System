package br.com.financial.expense;

import br.com.financial.sale.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PayablePaymentRequest(
    @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Payment amount must have at most 2 decimal places")
        BigDecimal amount,
    @NotNull(message = "Payment date is required") LocalDate paymentDate,
    @NotNull(message = "Payment method is required") PaymentMethod method,
    @Size(max = 255, message = "Reference must not exceed 255 characters") String reference) {}
