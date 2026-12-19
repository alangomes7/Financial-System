package br.com.financial.sale.controller;

import br.com.financial.sale.dto.CancelSaleRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.dto.UpdateInstallmentScheduleRequest;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.service.SaleService;
import br.com.financial.sale.service.SaleSummaryPdfService;
import br.com.financial.sale.service.SaleSummaryPdfService.GeneratedPdf;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
@RequestMapping("/api/sales")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class SaleController {

  private final SaleService saleService;
  private final SaleSummaryPdfService saleSummaryPdfService;

  @PostMapping
  public ResponseEntity<SaleResponse> createSale(@Valid @RequestBody CreateSaleRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(saleService.createSale(request));
  }

  @GetMapping
  public ResponseEntity<List<SaleResponse>> listSales(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) SaleStatus status,
      @RequestParam(defaultValue = "false") boolean includeCancelled) {
    return ResponseEntity.ok(saleService.listSales(customerId, status, includeCancelled));
  }

  @GetMapping("/summary-pdf")
  public ResponseEntity<byte[]> downloadSalesSummaryPdf(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) SaleStatus status) {
    GeneratedPdf pdf = saleSummaryPdfService.generateSalesSummaryPdf(customerId, status);
    return buildPdfResponse(pdf);
  }

  @GetMapping("/{id}/summary-pdf")
  public ResponseEntity<byte[]> downloadSingleSalePdf(@PathVariable UUID id) {
    GeneratedPdf pdf = saleSummaryPdfService.generateSingleSalePdf(id);
    return buildPdfResponse(pdf);
  }

  @GetMapping("/{id}")
  public ResponseEntity<SaleResponse> getSale(@PathVariable UUID id) {
    return ResponseEntity.ok(saleService.getSale(id));
  }

  @PostMapping("/{id}/confirm")
  public ResponseEntity<SaleResponse> confirmSale(@PathVariable UUID id) {
    return ResponseEntity.ok(saleService.confirmSale(id));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<SaleResponse> cancelSale(
      @PathVariable UUID id, @RequestBody(required = false) CancelSaleRequest request) {
    return ResponseEntity.ok(saleService.cancelSale(id, request));
  }

  @PutMapping("/{id}/installment-schedule")
  public ResponseEntity<SaleResponse> recalculateInstallmentSchedule(
      @PathVariable UUID id, @Valid @RequestBody UpdateInstallmentScheduleRequest request) {
    return ResponseEntity.ok(saleService.recalculateInstallmentSchedule(id, request));
  }

  private static ResponseEntity<byte[]> buildPdfResponse(GeneratedPdf pdf) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_PDF);
    headers.setContentDisposition(
        ContentDisposition.attachment().filename(pdf.fileName()).build());
    headers.setContentLength(pdf.content().length);
    return new ResponseEntity<>(pdf.content(), headers, HttpStatus.OK);
  }
}
