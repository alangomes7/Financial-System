package br.com.financial.fiscal;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/fiscal/birds")
@PreAuthorize("hasRole('COMPANY')")
public class BirdController {
  private final BirdService service;
  private final PrincipalResolver principalResolver;

  public BirdController(BirdService service, PrincipalResolver principalResolver) {
    this.service = service;
    this.principalResolver = principalResolver;
  }

  @PostMapping
  public ResponseEntity<BirdResponse> create(
      @Valid @RequestBody BirdRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    BirdResponse created = service.create(principal.companyId(), request, principal.accountId());
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping
  public ResponseEntity<PageResponse<BirdResponse>> list(
      @RequestParam(required = false) BirdStatus status,
      @PageableDefault(
              size = 20,
              sort = "createdAt",
              direction = org.springframework.data.domain.Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        PageResponse.from(service.list(principal.companyId(), status, pageable)));
  }

  @GetMapping("/{id}")
  public ResponseEntity<BirdResponse> get(@PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(service.get(principal.companyId(), id));
  }
}
