package br.com.financial.customer.controller;

import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.dto.UpdateCustomerRequest;
import br.com.financial.customer.service.CustomerService;
import br.com.financial.customer.service.CustomerService.CustomerPhotoDownload;
import br.com.financial.dashboard.dto.CustomerFinancialHistoryResponse;
import br.com.financial.dashboard.service.DashboardReportService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/customers")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class CustomerController {

  private final CustomerService customerService;
  private final DashboardReportService dashboardReportService;

  @PostMapping
  public ResponseEntity<CustomerResponse> createCustomer(
      @Valid @RequestBody CreateCustomerRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(customerService.createCustomer(request));
  }

  @GetMapping
  public ResponseEntity<List<CustomerResponse>> listCustomers(
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "false") boolean includeInactive) {
    return ResponseEntity.ok(customerService.listCustomers(search, includeInactive));
  }

  @GetMapping("/{id}")
  public ResponseEntity<CustomerResponse> getCustomer(@PathVariable UUID id) {
    return ResponseEntity.ok(customerService.getCustomer(id));
  }

  @GetMapping("/{id}/financial-history")
  public ResponseEntity<CustomerFinancialHistoryResponse> getCustomerFinancialHistory(
      @PathVariable UUID id) {
    return ResponseEntity.ok(dashboardReportService.getCustomerFinancialHistory(id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<CustomerResponse> updateCustomer(
      @PathVariable UUID id, @Valid @RequestBody UpdateCustomerRequest request) {
    return ResponseEntity.ok(customerService.updateCustomer(id, request));
  }

  @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<CustomerResponse> uploadCustomerPhoto(
      @PathVariable UUID id, @RequestPart("file") MultipartFile file) {
    return ResponseEntity.ok(customerService.uploadCustomerPhoto(id, file));
  }

  @DeleteMapping("/{id}/photo")
  public ResponseEntity<CustomerResponse> deleteCustomerPhoto(@PathVariable UUID id) {
    return ResponseEntity.ok(customerService.deleteCustomerPhoto(id));
  }

  @GetMapping("/{id}/photo")
  public ResponseEntity<Resource> getCustomerPhoto(@PathVariable UUID id) {
    CustomerPhotoDownload photo = customerService.loadCustomerPhoto(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(photo.contentType()))
        .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
        .body(photo.resource());
  }

  @PostMapping("/{id}/deactivate")
  public ResponseEntity<CustomerResponse> deactivateCustomer(@PathVariable UUID id) {
    return ResponseEntity.ok(customerService.deactivateCustomer(id));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deleteCustomer(@PathVariable UUID id) {
    customerService.deleteCustomer(id);
    return ResponseEntity.noContent().build();
  }
}
