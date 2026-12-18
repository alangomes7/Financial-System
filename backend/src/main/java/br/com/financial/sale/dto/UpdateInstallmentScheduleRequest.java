package br.com.financial.sale.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record UpdateInstallmentScheduleRequest(
    @NotNull(message = "First due date is required") LocalDate firstDueDate,
    @NotNull(message = "Payment day is required")
        @Min(value = 1, message = "Payment day must be between 1 and 28")
        @Max(value = 28, message = "Payment day must be between 1 and 28")
        Integer paymentDay) {}
