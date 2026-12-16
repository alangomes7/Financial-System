package br.com.financial.company.controller;

import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/company")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class CompanyProfileController {

  private final CompanyService companyService;

  @GetMapping("/me")
  public ResponseEntity<CompanyResponse> me() {
    return ResponseEntity.ok(companyService.getCurrentCompany());
  }
}
