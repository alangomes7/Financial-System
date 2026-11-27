package br.com.financial.sale;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PaymentAllocationResponse(
    UUID id,
    UUID paymentId,
    UUID receivableId,
    String amount,
    LocalDate paymentDate,
    PaymentMethod method,
    String reference,
    PaymentStatus status,
    Instant createdAt) {}
