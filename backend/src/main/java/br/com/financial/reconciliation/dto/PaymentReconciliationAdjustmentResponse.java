package br.com.financial.reconciliation.dto;

import br.com.financial.reconciliation.entity.FinancialSourceType;
import br.com.financial.reconciliation.entity.ReconciliationAdjustmentType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentReconciliationAdjustmentResponse(
    UUID id,
    UUID customerId,
    FinancialSourceType sourceType,
    UUID sourceId,
    UUID paymentId,
    UUID installmentId,
    ReconciliationAdjustmentType adjustmentType,
    BigDecimal amount,
    String description,
    Instant createdAt) {}
