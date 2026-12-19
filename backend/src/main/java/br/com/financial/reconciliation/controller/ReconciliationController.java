package br.com.financial.reconciliation.controller;

import br.com.financial.reconciliation.dto.ApplyCustomerCreditRequest;
import br.com.financial.reconciliation.dto.CustomerCreditResponse;
import br.com.financial.reconciliation.dto.CustomerDebitResponse;
import br.com.financial.reconciliation.dto.CustomerReconciliationSummaryResponse;
import br.com.financial.reconciliation.dto.SettleCustomerDebitRequest;
import br.com.financial.reconciliation.service.PaymentReconciliationService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reconciliation")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class ReconciliationController {

  private final PaymentReconciliationService reconciliationService;

  @GetMapping("/customers/{customerId}")
  public ResponseEntity<CustomerReconciliationSummaryResponse> getCustomerSummary(
      @PathVariable UUID customerId) {
    return ResponseEntity.ok(reconciliationService.getCustomerSummary(customerId));
  }

  @PostMapping("/credits/{creditId}/apply")
  public ResponseEntity<CustomerCreditResponse> applyCredit(
      @PathVariable UUID creditId, @Valid @RequestBody ApplyCustomerCreditRequest request) {
    return ResponseEntity.ok(reconciliationService.applyCredit(creditId, request));
  }

  @PostMapping("/debits/{debitId}/settle")
  public ResponseEntity<CustomerDebitResponse> settleDebit(
      @PathVariable UUID debitId, @Valid @RequestBody SettleCustomerDebitRequest request) {
    return ResponseEntity.ok(reconciliationService.settleDebit(debitId, request));
  }
}
