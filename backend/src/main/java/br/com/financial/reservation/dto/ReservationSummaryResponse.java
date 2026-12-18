package br.com.financial.reservation.dto;

import java.math.BigDecimal;

public record ReservationSummaryResponse(
    long totalReservationsCount,
    long activeReservationsCount,
    long pendingCount,
    long partiallyPaidCount,
    long fullyPaidCount,
    long deliveredCount,
    long cancelledCount,
    BigDecimal totalAgreedAmount,
    BigDecimal totalReceivedAmount,
    BigDecimal totalOutstandingAmount) {}
