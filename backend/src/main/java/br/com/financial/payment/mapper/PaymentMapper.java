package br.com.financial.payment.mapper;

import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.Payment;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

  public PaymentResponse toResponse(Payment payment) {
    return new PaymentResponse(
        payment.getId(),
        payment.getInstallmentId(),
        payment.getAmount(),
        payment.getPaymentMethod(),
        payment.getPaymentDate(),
        payment.getStatus(),
        payment.getTransactionReference(),
        payment.getNotes(),
        payment.getCreatedAt());
  }
}
