package br.com.financial.payment.controller;

import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.dto.UpdatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class PaymentController {

  private final PaymentService paymentService;

  @PostMapping("/installments/{installmentId}/payments")
  public ResponseEntity<PaymentResponse> registerPayment(
      @PathVariable UUID installmentId, @Valid @RequestBody CreatePaymentRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(paymentService.registerPayment(installmentId, request));
  }

  @GetMapping("/payments")
  public ResponseEntity<List<PaymentResponse>> listPayments(
      @RequestParam(required = false) UUID installmentId,
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) PaymentStatus status,
      @RequestParam(required = false) PaymentMethod paymentMethod) {
    return ResponseEntity.ok(
        paymentService.listPayments(installmentId, saleId, status, paymentMethod));
  }

  @GetMapping("/payments/{id}")
  public ResponseEntity<PaymentResponse> getPayment(@PathVariable UUID id) {
    return ResponseEntity.ok(paymentService.getPayment(id));
  }

  @PutMapping("/payments/{id}")
  public ResponseEntity<PaymentResponse> updatePayment(
      @PathVariable UUID id, @Valid @RequestBody UpdatePaymentRequest request) {
    return ResponseEntity.ok(paymentService.updatePayment(id, request));
  }

  @PostMapping("/payments/{id}/cancel")
  public ResponseEntity<PaymentResponse> cancelPayment(
      @PathVariable UUID id, @Valid @RequestBody(required = false) PaymentActionRequest request) {
    return ResponseEntity.ok(paymentService.cancelPayment(id, request));
  }

  @PostMapping("/payments/{id}/refund")
  public ResponseEntity<PaymentResponse> refundPayment(
      @PathVariable UUID id, @Valid @RequestBody(required = false) PaymentActionRequest request) {
    return ResponseEntity.ok(paymentService.refundPayment(id, request));
  }

  @DeleteMapping("/payments/{id}")
  public ResponseEntity<Void> deletePayment(@PathVariable UUID id) {
    paymentService.deletePayment(id);
    return ResponseEntity.noContent().build();
  }
}
