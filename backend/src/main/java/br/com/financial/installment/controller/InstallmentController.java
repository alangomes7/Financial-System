package br.com.financial.installment.controller;

import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.service.InstallmentService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/installments")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class InstallmentController {

  private final InstallmentService installmentService;

  @GetMapping
  public ResponseEntity<List<InstallmentResponse>> listInstallments(
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) InstallmentStatus status,
      @RequestParam(required = false) Boolean overdueOnly) {
    return ResponseEntity.ok(installmentService.listInstallments(saleId, status, overdueOnly));
  }

  @GetMapping("/{id}")
  public ResponseEntity<InstallmentResponse> getInstallment(@PathVariable UUID id) {
    return ResponseEntity.ok(installmentService.getInstallment(id));
  }
}
