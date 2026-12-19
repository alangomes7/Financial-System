package br.com.financial.payment.mapper;

import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.Payment;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

  public PaymentResponse toResponse(Payment payment) {
    return toResponse(payment, null, null, null, null, null, null);
  }

  public PaymentResponse toResponse(
      Payment payment,
      UUID saleId,
      Integer saleNumber,
      Integer installmentNumber,
      Integer totalInstallments) {
    return toResponse(payment, saleId, saleNumber, installmentNumber, totalInstallments, null, null);
  }

  public PaymentResponse toResponse(
      Payment payment,
      UUID saleId,
      Integer saleNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments) {
    return new PaymentResponse(
        payment.getId(),
        payment.getInstallmentId(),
        saleId,
        saleNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        payment.getAmount(),
        payment.getPaymentMethod(),
        payment.getPaymentDate(),
        payment.getStatus(),
        payment.getTransactionReference(),
        payment.getNotes(),
        payment.getCreatedAt());
  }
}
