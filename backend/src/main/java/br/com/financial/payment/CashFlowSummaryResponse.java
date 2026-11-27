package br.com.financial.payment;

import br.com.financial.sale.PaymentMethod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CashFlowSummaryResponse(
    String accountingBasis,
    String dateField,
    String formulaDescription,
    LocalDate dateFrom,
    LocalDate dateTo,
    BigDecimal totalInflows,
    BigDecimal totalOutflows,
    BigDecimal totalRefunds,
    BigDecimal netCashMovement,
    int postedTransactionCount,
    List<MethodCashFlowBreakdown> byMethod,
    List<CashAccountCashFlowBreakdown> byCashAccount,
    List<DailyCashFlowPoint> dailyMovements) {

  public record MethodCashFlowBreakdown(
      PaymentMethod method,
      BigDecimal inflows,
      BigDecimal outflows,
      BigDecimal netCashMovement,
      int transactionCount) {}

  public record CashAccountCashFlowBreakdown(
      UUID cashAccountId,
      String cashAccountName,
      BigDecimal inflows,
      BigDecimal outflows,
      BigDecimal netCashMovement,
      int transactionCount) {}

  public record DailyCashFlowPoint(
      LocalDate date, BigDecimal inflows, BigDecimal outflows, BigDecimal netCashMovement) {}
}
