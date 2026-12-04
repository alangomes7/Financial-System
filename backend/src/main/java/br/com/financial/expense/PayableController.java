package br.com.financial.expense;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.sale.ReasonRequest;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/payables")
@PreAuthorize("hasRole('COMPANY')")
public class PayableController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of(
          "dueDate",
          "originalAmount",
          "outstandingAmount",
          "status",
          "installmentNumber",
          "createdAt");

  private final ExpenseService expenseService;
  private final PrincipalResolver principalResolver;

  public PayableController(ExpenseService expenseService, PrincipalResolver principalResolver) {
    this.expenseService = expenseService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<AccountPayableResponse>> getPayables(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) UUID supplierId,
      @RequestParam(required = false) UUID expenseId,
      @RequestParam(required = false) UUID categoryId,
      @RequestParam(required = false) PayableStatus status,
      @RequestParam(required = false) LocalDate dueFrom,
      @RequestParam(required = false) LocalDate dueTo,
      @PageableDefault(size = 20, sort = "dueDate", direction = Sort.Direction.ASC)
          Pageable pageable,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported sort property: " + property);
            });

    Page<AccountPayableResponse> payables =
        expenseService.getPayables(
            principal.companyId(),
            search,
            supplierId,
            expenseId,
            categoryId,
            status,
            dueFrom,
            dueTo,
            pageable);
    return ResponseEntity.ok(PageResponse.from(payables));
  }

  @GetMapping("/{id}")
  public ResponseEntity<AccountPayableResponse> getPayable(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(expenseService.getPayableById(principal.companyId(), id));
  }

  @PostMapping("/{id}/payments")
  public ResponseEntity<AccountPayableResponse> recordPayablePayment(
      @PathVariable UUID id,
      @Valid @RequestBody PayablePaymentRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        expenseService.recordPayablePayment(
            principal.companyId(), id, request, principal.accountId()));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<AccountPayableResponse> cancelPayable(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        expenseService.cancelPayable(principal.companyId(), id, request, principal.accountId()));
  }
}
