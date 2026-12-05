package br.com.financial.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BalanceReconciliationResponse(
    Instant reconciledAt,
    int receivablesChecked,
    int payablesChecked,
    boolean balanced,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalReceivableOutstanding,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalPayableOutstanding,
    List<BalanceDiscrepancy> discrepancies) {

  public record BalanceDiscrepancy(
      String obligationType,
      UUID obligationId,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal originalAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal storedAllocatedAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal computedAllocatedAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal storedOutstandingAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal computedOutstandingAmount) {}
}
