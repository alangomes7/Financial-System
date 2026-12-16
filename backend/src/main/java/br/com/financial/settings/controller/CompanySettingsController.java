package br.com.financial.settings.controller;

import br.com.financial.settings.dto.CompanySettingsResponse;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
import br.com.financial.settings.service.CompanySettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
}
