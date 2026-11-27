package br.com.financial.payment;

import br.com.financial.sale.PaymentMethod;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance")
public class CashFlowController {

  private final PaymentService paymentService;

  public CashFlowController(PaymentService paymentService) {
    this.paymentService = paymentService;
  }

  @GetMapping("/cash-flow")
  public ResponseEntity<CashFlowSummaryResponse> getCashFlowSummary(
      @RequestParam(required = false) LocalDate dateFrom,
      @RequestParam(required = false) LocalDate dateTo,
      @RequestParam(required = false) UUID cashAccountId,
      @RequestParam(required = false) PaymentMethod method) {
    return ResponseEntity.ok(
        paymentService.getCashFlowSummary(dateFrom, dateTo, cashAccountId, method));
  }

  @GetMapping("/reconciliation")
  public ResponseEntity<BalanceReconciliationResponse> reconcileBalances(
      Authentication authentication) {
    return ResponseEntity.ok(
        paymentService.reconcileBalances(UUID.fromString(authentication.getName())));
  }
}
