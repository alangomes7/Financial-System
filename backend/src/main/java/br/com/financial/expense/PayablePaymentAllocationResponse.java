package br.com.financial.expense;

import br.com.financial.sale.PaymentAllocationModel;
import br.com.financial.sale.PaymentMethod;
import br.com.financial.sale.PaymentModel;
import br.com.financial.sale.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PayablePaymentAllocationResponse(
    UUID id,
    UUID paymentId,
    UUID payableId,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
    LocalDate paymentDate,
    PaymentMethod method,
    String reference,
    PaymentStatus status,
    Instant createdAt) {

  public static PayablePaymentAllocationResponse from(PaymentAllocationModel allocation) {
    PaymentModel payment = allocation.getPayment();
    return new PayablePaymentAllocationResponse(
        allocation.getId(),
        payment.getId(),
        allocation.getPayableId(),
        allocation.getAmount(),
        payment.getPaymentDate(),
        payment.getMethod(),
        payment.getReference(),
        payment.getStatus(),
        allocation.getCreatedAt());
  }
}
