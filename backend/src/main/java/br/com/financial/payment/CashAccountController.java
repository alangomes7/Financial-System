package br.com.financial.payment;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
public class CashAccountController {

  private final PaymentService paymentService;

  public CashAccountController(PaymentService paymentService) {
    this.paymentService = paymentService;
  }

  @GetMapping
  public ResponseEntity<List<CashAccountResponse>> getCashAccounts(
      @RequestParam(required = false) Boolean active) {
    return ResponseEntity.ok(paymentService.getCashAccounts(active));
  }

  @PostMapping
  public ResponseEntity<CashAccountResponse> createCashAccount(
      @Valid @RequestBody CashAccountRequest request, Authentication authentication) {
    CashAccountResponse created =
        paymentService.createCashAccount(request, UUID.fromString(authentication.getName()));
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PutMapping("/{id}")
  public ResponseEntity<CashAccountResponse> updateCashAccount(
      @PathVariable UUID id,
      @Valid @RequestBody CashAccountRequest request,
      Authentication authentication) {
    return ResponseEntity.ok(
        paymentService.updateCashAccount(id, request, UUID.fromString(authentication.getName())));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deactivateCashAccount(
      @PathVariable UUID id, Authentication authentication) {
    paymentService.deactivateCashAccount(id, UUID.fromString(authentication.getName()));
    return ResponseEntity.noContent().build();
  }
}
