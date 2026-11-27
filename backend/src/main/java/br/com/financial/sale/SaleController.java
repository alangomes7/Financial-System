package br.com.financial.sale;

import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/sales")
public class SaleController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("saleDate", "totalAmount", "status", "createdAt", "updatedAt");

  private final SaleService saleService;

  public SaleController(SaleService saleService) {
    this.saleService = saleService;
  }

  @GetMapping
  public ResponseEntity<PageResponse<SaleResponse>> getSales(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) SaleStatus status,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported sort property: " + property);
            });

    Page<SaleResponse> sales = saleService.getSales(search, customerId, status, pageable);
    return ResponseEntity.ok(PageResponse.from(sales));
  }

  @PostMapping
  public ResponseEntity<SaleResponse> createSale(
      @Valid @RequestBody SaleRequest request, Authentication authentication) {
    SaleResponse created =
        saleService.createSale(request, UUID.fromString(authentication.getName()));
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<SaleResponse> getSale(@PathVariable UUID id) {
    return ResponseEntity.ok(saleService.getSaleById(id));
  }

  @PostMapping("/{id}/confirm")
  public ResponseEntity<SaleResponse> confirmSale(
      @PathVariable UUID id, Authentication authentication) {
    return ResponseEntity.ok(
        saleService.confirmSale(id, UUID.fromString(authentication.getName())));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<SaleResponse> cancelSale(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    return ResponseEntity.ok(
        saleService.cancelSale(id, request, UUID.fromString(authentication.getName())));
  }

  @PostMapping("/{id}/payments")
  public ResponseEntity<SaleResponse> recordSalePayment(
      @PathVariable UUID id,
      @Valid @RequestBody SalePaymentRequest request,
      Authentication authentication) {
    return ResponseEntity.ok(
        saleService.recordSalePayment(id, request, UUID.fromString(authentication.getName())));
  }

  @GetMapping("/{id}/receivables")
  public ResponseEntity<List<AccountReceivableResponse>> getSaleReceivables(@PathVariable UUID id) {
    return ResponseEntity.ok(saleService.getSaleReceivables(id));
  }
}
