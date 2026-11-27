package br.com.financial.payment;

import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PaymentPostRequest(
    @NotNull(message = "Payment direction is required") PaymentDirection direction,
    @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Payment amount must have at most 2 decimal places")
        BigDecimal amount,
    @NotNull(message = "Payment date is required") LocalDate paymentDate,
    @NotNull(message = "Payment method is required") PaymentMethod method,
    UUID cashAccountId,
    @Size(max = 255, message = "Reference must not exceed 255 characters") String reference,
    @Size(max = 128, message = "Idempotency key must not exceed 128 characters")
        String idempotencyKey,
    @NotEmpty(message = "At least one allocation is required")
        List<@Valid PaymentAllocationItemRequest> allocations) {}
