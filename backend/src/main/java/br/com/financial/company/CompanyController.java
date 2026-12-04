package br.com.financial.company;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/company")
@PreAuthorize("hasRole('COMPANY')")
public class CompanyController {

  private final CompanyService companyService;
  private final PrincipalResolver principalResolver;

  public CompanyController(CompanyService companyService, PrincipalResolver principalResolver) {
    this.companyService = companyService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<CompanySettingsResponse> getSettings(Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(companyService.getSettings(principal.companyId()));
  }

  @PutMapping
  public ResponseEntity<CompanySettingsResponse> updateSettings(
      @Valid @RequestBody CompanySettingsRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(companyService.updateSettings(principal, request));
  }
}
