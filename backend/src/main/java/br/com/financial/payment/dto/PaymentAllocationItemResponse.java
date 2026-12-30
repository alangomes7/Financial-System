package br.com.financial.payment.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentAllocationItemResponse(
    UUID installmentId,
    Integer installmentNumber,
    BigDecimal allocatedAmount,
    Integer allocationOrder) {}
