package br.com.financial.payroll;

import jakarta.validation.constraints.NotBlank;

public record PayrollRecipientRequest(
    @NotBlank String name, String document, String contact, String notes) {}
