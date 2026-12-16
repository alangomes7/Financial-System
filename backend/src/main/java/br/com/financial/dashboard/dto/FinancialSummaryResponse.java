package br.com.financial.dashboard.dto;

import java.math.BigDecimal;

public record FinancialSummaryResponse(
    long confirmedSalesCount,
    long draftSalesCount,
    long cancelledSalesCount,
    BigDecimal totalSalesAmount,
    long confirmedPaymentsCount,
    BigDecimal totalReceivedPayments,
    BigDecimal totalOutstandingBalance,
    long overdueInstallmentsCount,
    BigDecimal overdueAmount) {}
