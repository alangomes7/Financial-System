package br.com.financial.installment.controller;

import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.dto.UpcomingPaymentsPageResponse;
import br.com.financial.installment.dto.UpdateInstallmentDueDateRequest;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import br.com.financial.installment.service.InstallmentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

  @GetMapping("/upcoming")
  public ResponseEntity<UpcomingPaymentsPageResponse> listUpcomingPayments(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) UpcomingPaymentStatus status,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "asc") String sortDir,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    return ResponseEntity.ok(
        installmentService.listUpcomingPayments(customerId, status, search, sortDir, page, size));
  }

  @GetMapping("/{id}")
  public ResponseEntity<InstallmentResponse> getInstallment(@PathVariable UUID id) {
    return ResponseEntity.ok(installmentService.getInstallment(id));
  }

  @PutMapping("/{id}/due-date")
  public ResponseEntity<InstallmentResponse> updateInstallmentDueDate(
      @PathVariable UUID id, @Valid @RequestBody UpdateInstallmentDueDateRequest request) {
    return ResponseEntity.ok(installmentService.updateInstallmentDueDate(id, request));
  }
}
