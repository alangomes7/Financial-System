package br.com.financial.payment;

import br.com.financial.sale.PaymentAllocationModel;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentAllocationDetailResponse(
    UUID id,
    UUID receivableId,
    UUID payableId,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
    Instant createdAt) {

  public static PaymentAllocationDetailResponse from(PaymentAllocationModel model) {
    return new PaymentAllocationDetailResponse(
        model.getId(),
        model.getReceivable() != null ? model.getReceivable().getId() : null,
        model.getPayableId(),
        model.getAmount(),
        model.getCreatedAt());
  }
}
