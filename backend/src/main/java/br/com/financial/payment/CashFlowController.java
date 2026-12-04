package br.com.financial.payment;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.sale.PaymentMethod;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance")
@PreAuthorize("hasRole('COMPANY')")
public class CashFlowController {

  private final PaymentService paymentService;
  private final PrincipalResolver principalResolver;

  public CashFlowController(PaymentService paymentService, PrincipalResolver principalResolver) {
    this.paymentService = paymentService;
    this.principalResolver = principalResolver;
  }

  @GetMapping("/cash-flow")
  public ResponseEntity<CashFlowSummaryResponse> getCashFlowSummary(
      @RequestParam(required = false) LocalDate dateFrom,
      @RequestParam(required = false) LocalDate dateTo,
      @RequestParam(required = false) UUID cashAccountId,
      @RequestParam(required = false) PaymentMethod method,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        paymentService.getCashFlowSummary(
            principal.companyId(), dateFrom, dateTo, cashAccountId, method));
  }

  @GetMapping("/reconciliation")
  public ResponseEntity<BalanceReconciliationResponse> reconcileBalances(
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        paymentService.reconcileBalances(principal.companyId(), principal.accountId()));
  }
}
