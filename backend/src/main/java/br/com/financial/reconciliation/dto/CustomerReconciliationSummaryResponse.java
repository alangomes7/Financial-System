package br.com.financial.reconciliation.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CustomerReconciliationSummaryResponse(
    UUID customerId,
    BigDecimal totalAvailableCredits,
    BigDecimal totalOutstandingDebits,
    List<CustomerCreditResponse> credits,
    List<CustomerDebitResponse> debits,
    List<PaymentReconciliationAdjustmentResponse> adjustments) {}
