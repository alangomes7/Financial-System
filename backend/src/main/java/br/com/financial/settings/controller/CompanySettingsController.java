package br.com.financial.settings.controller;

import br.com.financial.settings.dto.CompanySettingsResponse;
import br.com.financial.settings.dto.UpdateCompanyBrandingRequest;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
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
@RequestMapping("/api/settings")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class CompanySettingsController {

  private final CompanySettingsService companySettingsService;

  @GetMapping
  public ResponseEntity<CompanySettingsResponse> getSettings() {
    return ResponseEntity.ok(companySettingsService.getCurrentSettings());
  }

  @PutMapping
  public ResponseEntity<CompanySettingsResponse> updateSettings(
      @Valid @RequestBody UpdateCompanySettingsRequest request) {
    return ResponseEntity.ok(companySettingsService.updateCurrentSettings(request));
  }

  @PutMapping("/branding")
  public ResponseEntity<CompanySettingsResponse> updateBranding(
      @Valid @RequestBody UpdateCompanyBrandingRequest request) {
    return ResponseEntity.ok(companySettingsService.updateCurrentBranding(request));
  }

  @PostMapping(value = "/branding/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<CompanySettingsResponse> uploadBrandingLogo(
      @RequestPart("file") MultipartFile file) {
    return ResponseEntity.ok(companySettingsService.uploadCompanyLogo(file));
  }

  @GetMapping("/branding/logo")
  public ResponseEntity<Resource> getBrandingLogo() {
    CompanyLogoDownload logo = companySettingsService.loadCompanyLogo();
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(logo.contentType()))
        .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
        .body(logo.resource());
  }

  @DeleteMapping("/branding/logo")
  public ResponseEntity<CompanySettingsResponse> deleteBrandingLogo() {
    return ResponseEntity.ok(companySettingsService.deleteCompanyLogo());
  }
}
