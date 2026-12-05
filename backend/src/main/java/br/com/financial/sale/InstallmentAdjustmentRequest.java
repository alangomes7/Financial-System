package br.com.financial.sale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InstallmentAdjustmentRequest(
    @NotEmpty(message = "At least one open installment is required")
        @Size(max = 120, message = "A schedule must not exceed 120 installments")
        List<@Valid InstallmentBalanceAdjustment> installments) {}
