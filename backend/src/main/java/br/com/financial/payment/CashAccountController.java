package br.com.financial.payment;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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
@RequestMapping("/api/v1/finance/cash-accounts")
@PreAuthorize("hasRole('COMPANY')")
public class CashAccountController {

  private final PaymentService paymentService;
  private final PrincipalResolver principalResolver;

  public CashAccountController(PaymentService paymentService, PrincipalResolver principalResolver) {
    this.paymentService = paymentService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<List<CashAccountResponse>> getCashAccounts(
      @RequestParam(required = false) Boolean active, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(paymentService.getCashAccounts(principal.companyId(), active));
  }

  @PostMapping
  public ResponseEntity<CashAccountResponse> createCashAccount(
      @Valid @RequestBody CashAccountRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    CashAccountResponse created =
        paymentService.createCashAccount(principal.companyId(), request, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PutMapping("/{id}")
  public ResponseEntity<CashAccountResponse> updateCashAccount(
      @PathVariable UUID id,
      @Valid @RequestBody CashAccountRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        paymentService.updateCashAccount(
            principal.companyId(), id, request, principal.accountId()));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deactivateCashAccount(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    paymentService.deactivateCashAccount(principal.companyId(), id, principal.accountId());
    return ResponseEntity.noContent().build();
  }
}
