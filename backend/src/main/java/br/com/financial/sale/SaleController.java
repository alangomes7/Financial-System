package br.com.financial.sale;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.sale.SaleDocumentPdfService.SalePdfDocument;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/sales")
@PreAuthorize("hasRole('COMPANY')")
public class SaleController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("saleDate", "totalAmount", "status", "createdAt", "updatedAt");

  private final SaleService saleService;
  private final SaleDocumentPdfService saleDocumentPdfService;
  private final PrincipalResolver principalResolver;

  public SaleController(
      SaleService saleService,
      SaleDocumentPdfService saleDocumentPdfService,
      PrincipalResolver principalResolver) {
    this.saleService = saleService;
    this.saleDocumentPdfService = saleDocumentPdfService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<SaleResponse>> getSales(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) SaleStatus status,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported sort property: " + property);
            });

    Page<SaleResponse> sales =
        saleService.getSales(principal.companyId(), search, customerId, status, pageable);
    return ResponseEntity.ok(PageResponse.from(sales));
  }

  @PostMapping
  public ResponseEntity<SaleResponse> createSale(
      @Valid @RequestBody SaleRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    SaleResponse created =
        saleService.createSale(principal.companyId(), request, principal.accountId());
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<SaleResponse> getSale(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(saleService.getSaleById(principal.companyId(), id));
  }

  @PostMapping("/{id}/confirm")
  public ResponseEntity<SaleResponse> confirmSale(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.confirmSale(principal.companyId(), id, principal.accountId()));
  }

  @PutMapping("/{id}/installments")
  public ResponseEntity<SaleResponse> adjustInstallments(
      @PathVariable UUID id,
      @Valid @RequestBody InstallmentAdjustmentRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.adjustInstallments(principal.companyId(), id, request, principal.accountId()));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<SaleResponse> cancelSale(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.cancelSale(principal.companyId(), id, request, principal.accountId()));
  }

  @PostMapping("/{id}/payments")
  public ResponseEntity<SaleResponse> recordSalePayment(
      @PathVariable UUID id,
      @Valid @RequestBody SalePaymentRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        saleService.recordSalePayment(principal.companyId(), id, request, principal.accountId()));
  }

  @GetMapping("/{id}/receivables")
  public ResponseEntity<List<AccountReceivableResponse>> getSaleReceivables(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(saleService.getSaleReceivables(principal.companyId(), id));
  }

  @GetMapping("/{id}/pdf")
  public ResponseEntity<byte[]> downloadSalePdf(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    SalePdfDocument pdf = saleDocumentPdfService.generateSalePdf(principal.companyId(), id);
    ContentDisposition disposition =
        ContentDisposition.attachment().filename(pdf.filename(), StandardCharsets.UTF_8).build();
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(pdf.content());
  }
}
