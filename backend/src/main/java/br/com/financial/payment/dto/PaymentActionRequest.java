package br.com.financial.payment.dto;

import jakarta.validation.constraints.Size;

public record PaymentActionRequest(@Size(max = 2000) String notes) {}
