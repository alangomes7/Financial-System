package br.com.financial.dashboard.dto;

import java.math.BigDecimal;

public record MonthlyFinancialReportItemResponse(
    int year,
    int month,
    String yearMonth,
    long salesCount,
    BigDecimal totalSalesAmount,
    long receivedPaymentsCount,
    BigDecimal totalReceivedAmount,
    BigDecimal scheduledInstallmentsAmount,
    BigDecimal outstandingInstallmentsAmount) {}
