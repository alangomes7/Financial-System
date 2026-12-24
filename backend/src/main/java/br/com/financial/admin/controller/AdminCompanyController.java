package br.com.financial.admin.controller;

import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.company.dto.ResetCompanyCredentialsRequest;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.company.entity.CompanyStatus;
import br.com.financial.company.service.CompanyService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/companies")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
@RequiredArgsConstructor
public class AdminCompanyController {

  private final CompanyService companyService;

  @PostMapping
  public ResponseEntity<CompanyResponse> createCompany(
      @Valid @RequestBody CreateCompanyRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(companyService.createCompany(request));
  }

  @GetMapping
  public ResponseEntity<List<CompanyResponse>> listCompanies(
      @RequestParam(required = false) CompanyStatus status) {
    return ResponseEntity.ok(companyService.listCompanies(status));
  }

  @GetMapping("/{id}")
  public ResponseEntity<CompanyResponse> getCompany(@PathVariable UUID id) {
    return ResponseEntity.ok(companyService.getCompany(id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<CompanyResponse> updateCompany(
      @PathVariable UUID id, @Valid @RequestBody UpdateCompanyRequest request) {
    return ResponseEntity.ok(companyService.updateCompany(id, request));
  }

  @PutMapping("/{id}/credentials")
  public ResponseEntity<CompanyResponse> resetCompanyCredentials(
      @PathVariable UUID id, @Valid @RequestBody ResetCompanyCredentialsRequest request) {
    return ResponseEntity.ok(companyService.resetCompanyCredentials(id, request));
  }

  @PostMapping("/{id}/activate")
  public ResponseEntity<CompanyResponse> activateCompany(@PathVariable UUID id) {
    return ResponseEntity.ok(companyService.activateCompany(id));
  }

  @PostMapping("/{id}/deactivate")
  public ResponseEntity<CompanyResponse> deactivateCompany(@PathVariable UUID id) {
    return ResponseEntity.ok(companyService.deactivateCompany(id));
  }
}
