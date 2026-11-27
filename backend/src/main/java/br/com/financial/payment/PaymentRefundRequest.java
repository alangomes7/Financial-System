package br.com.financial.payment;

import br.com.financial.sale.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PaymentRefundRequest(
    @NotNull(message = "Refund amount is required")
        @DecimalMin(value = "0.01", message = "Refund amount must be greater than zero")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Refund amount must have at most 2 decimal places")
        BigDecimal amount,
    @NotNull(message = "Refund date is required") LocalDate paymentDate,
    @NotNull(message = "Refund method is required") PaymentMethod method,
    UUID cashAccountId,
    @NotBlank(message = "Refund reason is required")
        @Size(max = 500, message = "Refund reason must not exceed 500 characters")
        String reason,
    @Size(max = 255, message = "Reference must not exceed 255 characters") String reference) {}
