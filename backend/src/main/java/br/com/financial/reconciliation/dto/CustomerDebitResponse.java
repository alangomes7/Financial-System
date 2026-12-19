package br.com.financial.reconciliation.dto;

import br.com.financial.reconciliation.entity.CustomerDebitStatus;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerDebitResponse(
    UUID id,
    UUID customerId,
    FinancialSourceType sourceType,
    UUID sourceId,
    BigDecimal originalAmount,
    BigDecimal paidAmount,
    BigDecimal remainingBalance,
    CustomerDebitStatus status,
    String notes,
    Instant createdAt,
    Instant updatedAt) {}
