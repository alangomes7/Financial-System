package br.com.financial.reservation.dto;

import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ReservationPaymentResponse(
    UUID id,
    UUID reservationId,
    BigDecimal amount,
    PaymentMethod paymentMethod,
    Instant paymentDate,
    PaymentStatus status,
    String transactionReference,
    String notes,
    Instant createdAt) {}
