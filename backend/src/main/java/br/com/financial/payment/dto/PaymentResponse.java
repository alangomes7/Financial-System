package br.com.financial.payment.dto;

import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
    UUID id,
    UUID installmentId,
    BigDecimal amount,
    PaymentMethod paymentMethod,
    Instant paymentDate,
    PaymentStatus status,
    String transactionReference,
    String notes,
    Instant createdAt) {}
