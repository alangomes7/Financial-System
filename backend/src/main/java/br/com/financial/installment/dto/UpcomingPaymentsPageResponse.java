package br.com.financial.installment.dto;

import java.math.BigDecimal;
import java.util.List;

public record UpcomingPaymentsPageResponse(
    List<UpcomingPaymentItemResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    BigDecimal totalOutstandingAmount,
    long overdueCount,
    long dueTodayCount,
    long upcomingCount,
    long partiallyPaidCount) {}
