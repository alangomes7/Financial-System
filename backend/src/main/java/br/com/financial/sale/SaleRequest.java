package br.com.financial.sale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SaleRequest(
    @NotNull(message = "Customer is required") UUID customerId,
    LocalDate saleDate,
    Boolean confirmImmediately,
    @NotEmpty(message = "Sale must contain at least one item") @Valid List<SaleItemRequest> items,
    @DecimalMin(value = "0", message = "Sale discount must not be negative")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Sale discount supports up to 2 decimal places")
        BigDecimal saleDiscount,
    @DecimalMin(value = "0", message = "Additional charges must not be negative")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "Additional charges supports up to 2 decimal places")
        BigDecimal additionalCharges,
    @Size(max = 1000, message = "Notes must not exceed 1000 characters") String notes,
    @Min(value = 1, message = "Installment count must be at least 1")
        @Max(value = 120, message = "Installment count must not exceed 120")
        Integer installmentCount,
    LocalDate firstDueDate,
    @Min(value = 1, message = "Installment interval days must be at least 1")
        @Max(value = 365, message = "Installment interval days must not exceed 365")
        Integer installmentIntervalDays,
    @Valid List<InstallmentRequest> installments) {}
