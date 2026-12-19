package br.com.financial.reconciliation.dto;

import br.com.financial.reconciliation.entity.CustomerCreditStatus;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerCreditResponse(
    UUID id,
    UUID customerId,
    FinancialSourceType sourceType,
    UUID sourceId,
    BigDecimal originalAmount,
    BigDecimal availableAmount,
    BigDecimal consumedAmount,
    CustomerCreditStatus status,
    String notes,
    Instant createdAt,
    Instant updatedAt) {}
