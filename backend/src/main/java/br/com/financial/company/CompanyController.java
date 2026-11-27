package br.com.financial.company;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/company")
public class CompanyController {

  private final CompanyService companyService;

  public CompanyController(CompanyService companyService) {
    this.companyService = companyService;
  }

  @GetMapping
  public ResponseEntity<CompanySettingsResponse> getSettings() {
    return ResponseEntity.ok(companyService.getSettings());
  }

  @PutMapping
  public ResponseEntity<CompanySettingsResponse> updateSettings(
      @Valid @RequestBody CompanySettingsRequest request, Authentication authentication) {
    return ResponseEntity.ok(
        companyService.updateSettings(request, UUID.fromString(authentication.getName())));
  }
}
