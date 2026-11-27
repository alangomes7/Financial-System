package br.com.financial.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BalanceReconciliationResponse(
    Instant reconciledAt,
    int receivablesChecked,
    int payablesChecked,
    boolean balanced,
    BigDecimal totalReceivableOutstanding,
    BigDecimal totalPayableOutstanding,
    List<BalanceDiscrepancy> discrepancies) {

  public record BalanceDiscrepancy(
      String obligationType,
      UUID obligationId,
      BigDecimal originalAmount,
      BigDecimal storedAllocatedAmount,
      BigDecimal computedAllocatedAmount,
      BigDecimal storedOutstandingAmount,
      BigDecimal computedOutstandingAmount) {}
}
