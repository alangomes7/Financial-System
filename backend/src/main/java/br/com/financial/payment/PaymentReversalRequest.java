package br.com.financial.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PaymentReversalRequest(
    @NotBlank(message = "Reversal reason is required")
        @Size(max = 500, message = "Reversal reason must not exceed 500 characters")
        String reason,
    LocalDate reversalDate) {}
