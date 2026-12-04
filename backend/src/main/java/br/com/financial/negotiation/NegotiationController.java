package br.com.financial.negotiation;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/finance/negotiations")
@PreAuthorize("hasRole('COMPANY')")
public class NegotiationController {
  private final NegotiationService service;
  private final PrincipalResolver principalResolver;

  public NegotiationController(NegotiationService s, PrincipalResolver principalResolver) {
    this.service = s;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<NegotiationResponse>> search(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) UUID receivableId,
      @RequestParam(required = false) NegotiationStatus status,
      @RequestParam(required = false) Boolean pendingFollowUp,
      @RequestParam(required = false) Boolean overdue,
      @PageableDefault(size = 20, sort = "nextFollowUpDate", direction = Sort.Direction.ASC)
          Pageable pageable,
      Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.ok(
        PageResponse.from(
            service.search(
                principal.companyId(),
                customerId,
                receivableId,
                status,
                pendingFollowUp,
                overdue,
                pageable)));
  }

  @GetMapping("/{id}")
  public NegotiationResponse get(@PathVariable UUID id, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.get(principal.companyId(), id);
  }

  @PostMapping
  public ResponseEntity<NegotiationResponse> create(
      @Valid @RequestBody NegotiationRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(service.create(principal.companyId(), request, principal.accountId()));
  }

  @PostMapping("/{id}/interactions")
  public NegotiationResponse interaction(
      @PathVariable UUID id, @Valid @RequestBody InteractionRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.addInteraction(principal.companyId(), id, request, principal.accountId());
  }

  @PostMapping("/{id}/attachments")
  public NegotiationResponse attachment(
      @PathVariable UUID id, @Valid @RequestBody AttachmentRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.addAttachment(principal.companyId(), id, request, principal.accountId());
  }
}
