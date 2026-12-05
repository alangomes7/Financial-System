package br.com.financial.payment;

import br.com.financial.sale.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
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
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalInflows,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalOutflows,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalRefunds,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netCashMovement,
    int postedTransactionCount,
    List<MethodCashFlowBreakdown> byMethod,
    List<CashAccountCashFlowBreakdown> byCashAccount,
    List<DailyCashFlowPoint> dailyMovements) {

  public record MethodCashFlowBreakdown(
      PaymentMethod method,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal inflows,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal outflows,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netCashMovement,
      int transactionCount) {}

  public record CashAccountCashFlowBreakdown(
      UUID cashAccountId,
      String cashAccountName,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal inflows,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal outflows,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netCashMovement,
      int transactionCount) {}

  public record DailyCashFlowPoint(
      LocalDate date,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal inflows,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal outflows,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netCashMovement) {}
}
