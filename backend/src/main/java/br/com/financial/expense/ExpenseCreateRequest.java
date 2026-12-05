package br.com.financial.expense;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseCreateRequest(
    @NotNull(message = "Expense category is required") UUID categoryId,
    UUID supplierId,
    @Size(max = 200, message = "Supplier name must not exceed 200 characters") String supplierName,
    @NotBlank(message = "Description is required")
        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,
    @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Amount must have at most 2 decimal places")
        BigDecimal amount,
    @NotNull(message = "Issue date is required") LocalDate issueDate,
    @NotNull(message = "Due date is required") LocalDate dueDate,
    Boolean recurring,
    RecurrenceInterval recurrenceInterval,
    @Min(value = 2, message = "Recurrence occurrences must be at least 2")
        @Max(value = 60, message = "Recurrence occurrences must not exceed 60")
        Integer recurrenceOccurrences,
    @Size(max = 1000, message = "Notes must not exceed 1000 characters") String notes) {}
