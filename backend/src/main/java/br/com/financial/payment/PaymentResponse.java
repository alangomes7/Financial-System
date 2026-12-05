package br.com.financial.payment;

import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentMethod;
import br.com.financial.sale.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PaymentResponse(
    UUID id,
    PaymentDirection direction,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
    LocalDate paymentDate,
    PaymentMethod method,
    UUID cashAccountId,
    String cashAccountName,
    String reference,
    boolean refund,
    UUID reversesPaymentId,
    PaymentStatus status,
    String idempotencyKey,
    String reversalReason,
    Instant reversedAt,
    UUID reversedBy,
    UUID createdBy,
    Instant createdAt,
    List<PaymentAllocationDetailResponse> allocations) {}
