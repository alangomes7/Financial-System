package br.com.financial.dashboard.dto;

import java.math.BigDecimal;
import java.util.List;

public record MonthlyFinancialReportResponse(
    int year,
    BigDecimal annualSalesAmount,
    BigDecimal annualReceivedAmount,
    List<MonthlyFinancialReportItemResponse> months) {}
