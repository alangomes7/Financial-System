package br.com.financial.payroll;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payroll")
@PreAuthorize("hasRole('COMPANY')")
public class PayrollStatementController {
  private final PayrollStatementService service;
  private final PrincipalResolver principalResolver;

  public PayrollStatementController(
      PayrollStatementService service, PrincipalResolver principalResolver) {
    this.service = service;
    this.principalResolver = principalResolver;
  }

  @PostMapping("/recipients")
  public ResponseEntity<Void> createRecipient(
      @Valid @RequestBody PayrollRecipientRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    service.createRecipient(principal.companyId(), request, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).build();
  }

  @PostMapping("/periods")
  public ResponseEntity<PayrollPeriodResponse> createPeriod(
      @Valid @RequestBody PayrollPeriodRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(service.createPeriod(principal.companyId(), request, principal.accountId()));
  }

  @GetMapping("/periods")
  public PageResponse<PayrollPeriodResponse> list(
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to,
      Pageable pageable,
      Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return PageResponse.from(service.list(principal.companyId(), from, to, pageable));
  }

  @PutMapping("/periods/{id}")
  public ResponseEntity<PayrollPeriodResponse> correct(
      @PathVariable UUID id,
      @Valid @RequestBody PayrollPeriodRequest request,
      Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.ok(
        service.correct(principal.companyId(), id, request, principal.accountId()));
  }

  @GetMapping("/periods/{id}/pdf")
  public ResponseEntity<byte[]> pdf(@PathVariable UUID id, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=internal-payment-statement-" + id + ".pdf")
        .body(service.pdf(principal.companyId(), id, principal.accountId()));
  }
}
