package br.com.financial.installment.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record UpdateInstallmentDueDateRequest(
    @NotNull(message = "Due date is required") LocalDate dueDate) {}
