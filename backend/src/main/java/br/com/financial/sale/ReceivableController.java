package br.com.financial.sale;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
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
@RequestMapping("/api/v1/finance/receivables")
@PreAuthorize("hasRole('COMPANY')")
public class ReceivableController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of(
          "dueDate",
          "originalAmount",
          "outstandingAmount",
          "status",
          "installmentNumber",
          "createdAt");

  private final SaleService saleService;
  private final PrincipalResolver principalResolver;

  public ReceivableController(SaleService saleService, PrincipalResolver principalResolver) {
    this.saleService = saleService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<AccountReceivableResponse>> getReceivables(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) ReceivableStatus status,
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

    Page<AccountReceivableResponse> receivables =
        saleService.getReceivables(
            principal.companyId(), search, customerId, saleId, status, dueFrom, dueTo, pageable);
    return ResponseEntity.ok(PageResponse.from(receivables));
  }

  @GetMapping("/{id}")
  public ResponseEntity<AccountReceivableResponse> getReceivable(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(saleService.getReceivableById(principal.companyId(), id));
  }

  @PostMapping("/{id}/payments")
  public ResponseEntity<AccountReceivableResponse> recordReceivablePayment(
      @PathVariable UUID id,
      @Valid @RequestBody SalePaymentRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.recordReceivablePayment(
            principal.companyId(), id, request, principal.accountId()));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<AccountReceivableResponse> cancelReceivable(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.cancelReceivable(principal.companyId(), id, request, principal.accountId()));
  }

  @PostMapping("/{id}/write-off")
  public ResponseEntity<AccountReceivableResponse> writeOffReceivable(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.writeOffReceivable(principal.companyId(), id, request, principal.accountId()));
  }
}
