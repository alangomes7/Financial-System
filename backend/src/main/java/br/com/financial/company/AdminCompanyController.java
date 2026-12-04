package br.com.financial.company;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/admin/companies")
@PreAuthorize("hasRole('SYSTEM_ADMINISTRATOR')")
public class AdminCompanyController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("legalName", "displayName", "createdAt", "updatedAt", "active");

  private final CompanyService companyService;
  private final PrincipalResolver principalResolver;

  public AdminCompanyController(
      CompanyService companyService, PrincipalResolver principalResolver) {
    this.companyService = companyService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<AdminCompanyResponse>> listCompanies(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) Boolean active,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    principalResolver.requireSystemAdmin(authentication);
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported sort property: " + property);
            });
    Page<AdminCompanyResponse> companies = companyService.listCompanies(search, active, pageable);
    return ResponseEntity.ok(PageResponse.from(companies));
  }

  @GetMapping("/{id}")
  public ResponseEntity<AdminCompanyResponse> getCompany(
      @PathVariable UUID id, Authentication authentication) {
    principalResolver.requireSystemAdmin(authentication);
    return ResponseEntity.ok(companyService.getCompany(id));
  }

  @PostMapping
  public ResponseEntity<AdminCompanyResponse> createCompany(
      @Valid @RequestBody AdminCompanyCreateRequest request, Authentication authentication) {
    AuthenticatedPrincipal admin = principalResolver.requireSystemAdmin(authentication);
    AdminCompanyResponse created = companyService.createCompany(request, admin);
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @PutMapping("/{id}")
  public ResponseEntity<AdminCompanyResponse> updateCompany(
      @PathVariable UUID id,
      @Valid @RequestBody AdminCompanyUpdateRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal admin = principalResolver.requireSystemAdmin(authentication);
    return ResponseEntity.ok(companyService.updateCompany(id, request, admin));
  }

  @PostMapping("/{id}/activate")
  public ResponseEntity<AdminCompanyResponse> activateCompany(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal admin = principalResolver.requireSystemAdmin(authentication);
    return ResponseEntity.ok(companyService.activateCompany(id, admin));
  }

  @PostMapping("/{id}/deactivate")
  public ResponseEntity<AdminCompanyResponse> deactivateCompany(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal admin = principalResolver.requireSystemAdmin(authentication);
    return ResponseEntity.ok(companyService.deactivateCompany(id, admin));
  }

  @PostMapping("/{id}/reset-password")
  public ResponseEntity<Void> resetPassword(
      @PathVariable UUID id,
      @Valid @RequestBody AdminCompanyResetPasswordRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal admin = principalResolver.requireSystemAdmin(authentication);
    companyService.resetCompanyPassword(id, request, admin);
    return ResponseEntity.noContent().build();
  }
}
