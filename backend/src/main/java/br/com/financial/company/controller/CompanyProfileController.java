package br.com.financial.company.controller;

import br.com.financial.auth.dto.ChangePasswordRequest;
import br.com.financial.auth.dto.CurrentUserResponse;
import br.com.financial.auth.dto.UpdateOwnCredentialsRequest;
import br.com.financial.auth.service.AuthService;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.company.service.CompanyService;
import br.com.financial.security.AuthenticatedPrincipal;
import br.com.financial.settings.dto.CompanySettingsResponse;
import br.com.financial.settings.dto.UpdateCompanyBrandingRequest;
import br.com.financial.settings.service.CompanySettingsService;
import br.com.financial.settings.service.CompanySettingsService.CompanyLogoDownload;
import jakarta.validation.Valid;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/company")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class CompanyProfileController {

  private final CompanyService companyService;
  private final CompanySettingsService companySettingsService;
  private final AuthService authService;

  @GetMapping("/me")
  public ResponseEntity<CompanyResponse> me() {
    return ResponseEntity.ok(companyService.getCurrentCompany());
  }

  @PutMapping("/me")
  public ResponseEntity<CompanyResponse> updateMe(
      @Valid @RequestBody UpdateCompanyRequest request) {
    return ResponseEntity.ok(companyService.updateCurrentCompany(request));
  }

  @PutMapping("/me/credentials")
  public ResponseEntity<CurrentUserResponse> updateMyCredentials(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @Valid @RequestBody UpdateOwnCredentialsRequest request) {
    return ResponseEntity.ok(authService.updateOwnCredentials(principal, request));
  }

  @PostMapping("/me/change-password")
  public ResponseEntity<Void> changeMyPassword(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @Valid @RequestBody ChangePasswordRequest request) {
    authService.changeCompanyPassword(principal, request);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/me/branding")
  public ResponseEntity<CompanySettingsResponse> updateMyBranding(
      @Valid @RequestBody UpdateCompanyBrandingRequest request) {
    return ResponseEntity.ok(companySettingsService.updateCurrentBranding(request));
  }

  @PostMapping(value = "/me/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<CompanySettingsResponse> uploadMyLogo(
      @RequestPart("file") MultipartFile file) {
    return ResponseEntity.ok(companySettingsService.uploadCompanyLogo(file));
  }

  @GetMapping("/me/logo")
  public ResponseEntity<Resource> getMyLogo() {
    CompanyLogoDownload logo = companySettingsService.loadCompanyLogo();
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(logo.contentType()))
        .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
        .body(logo.resource());
  }

  @DeleteMapping("/me/logo")
  public ResponseEntity<CompanySettingsResponse> deleteMyLogo() {
    return ResponseEntity.ok(companySettingsService.deleteCompanyLogo());
  }
}
