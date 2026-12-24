package br.com.financial.reservation.dto;

import java.math.BigDecimal;

public record ReservationSummaryResponse(
    long totalReservationsCount,
    long activeReservationsCount,
    long pendingCount,
    long confirmedCount,
    long salleCount,
    long cancelledCount,
    BigDecimal totalAgreedAmount,
    BigDecimal totalReceivedAmount,
    BigDecimal totalOutstandingAmount) {}
