package br.com.financial.expense;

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
@RequestMapping("/api/v1/finance/expense-categories")
@PreAuthorize("hasRole('COMPANY')")
public class ExpenseCategoryController {

  private final ExpenseService expenseService;
  private final PrincipalResolver principalResolver;

  public ExpenseCategoryController(
      ExpenseService expenseService, PrincipalResolver principalResolver) {
    this.expenseService = expenseService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<List<ExpenseCategoryResponse>> getCategories(
      @RequestParam(required = false) Boolean active, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(expenseService.getCategories(principal.companyId(), active));
  }

  @PostMapping
  public ResponseEntity<ExpenseCategoryResponse> createCategory(
      @Valid @RequestBody ExpenseCategoryRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    ExpenseCategoryResponse created =
        expenseService.createCategory(principal.companyId(), request, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PutMapping("/{id}")
  public ResponseEntity<ExpenseCategoryResponse> updateCategory(
      @PathVariable UUID id,
      @Valid @RequestBody ExpenseCategoryRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        expenseService.updateCategory(principal.companyId(), id, request, principal.accountId()));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deactivateCategory(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    expenseService.deactivateCategory(principal.companyId(), id, principal.accountId());
    return ResponseEntity.noContent().build();
  }
}
