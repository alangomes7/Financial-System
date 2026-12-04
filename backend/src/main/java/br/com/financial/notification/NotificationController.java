package br.com.financial.notification;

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
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasRole('COMPANY')")
public class NotificationController {
  private final ReminderService service;
  private final PrincipalResolver principalResolver;

  public NotificationController(ReminderService service, PrincipalResolver principalResolver) {
    this.service = service;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<ReminderResponse>> history(
      @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.ok(PageResponse.from(service.history(principal.companyId(), pageable)));
  }

  @PostMapping("/generate")
  public Map<String, Integer> generate(Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return Map.of("created", service.generate(principal.companyId(), principal.accountId()));
  }

  @PostMapping("/send")
  public ResponseEntity<ReminderResponse> send(
      @Valid @RequestBody ManualReminderRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(service.sendManual(principal.companyId(), request, principal.accountId()));
  }

  @PostMapping("/{id}/retry")
  public ReminderResponse retry(@PathVariable UUID id, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.retry(principal.companyId(), id);
  }

  @GetMapping("/rules")
  public List<ReminderRuleModel> rules(Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.listRules(principal.companyId());
  }

  @PutMapping("/rules/{id}")
  public ReminderRuleModel updateRule(
      @PathVariable UUID id, @Valid @RequestBody ReminderRuleRequest request, Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.updateRule(principal.companyId(), id, request);
  }

  @PutMapping("/preferences/{customerId}")
  public PreferenceRequest preferences(
      @PathVariable UUID customerId,
      @Valid @RequestBody PreferenceRequest request,
      Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    return service.updatePreferences(
        principal.companyId(), customerId, request, principal.accountId());
  }
}
