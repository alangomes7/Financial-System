package br.com.financial.product;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/products")
@PreAuthorize("hasRole('COMPANY')")
public class ProductController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("code", "description", "kind", "createdAt", "updatedAt");
  private static final Set<String> MOVEMENT_SORTABLE_PROPERTIES = Set.of("occurredAt");
  private static final Set<String> INVOICE_LINE_SORTABLE_PROPERTIES = Set.of("importedAt");

  private final ProductService productService;
  private final PrincipalResolver principalResolver;

  public ProductController(ProductService productService, PrincipalResolver principalResolver) {
    this.productService = productService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<ProductResponse>> getProducts(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) ProductKind kind,
      @RequestParam(required = false) Boolean active,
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

    Page<ProductResponse> products =
        productService.getProducts(principal.companyId(), search, kind, active, pageable);
    return ResponseEntity.ok(PageResponse.from(products));
  }

  @PostMapping
  public ResponseEntity<ProductResponse> createProduct(
      @Valid @RequestBody ProductRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    ProductResponse created =
        productService.createProduct(principal.companyId(), request, principal.accountId());
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<ProductResponse> getProduct(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(productService.getProductById(principal.companyId(), id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<ProductResponse> updateProduct(
      @PathVariable UUID id,
      @Valid @RequestBody ProductRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        productService.updateProduct(principal.companyId(), id, request, principal.accountId()));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<ProductResponse> deactivateProduct(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        productService.deactivateProduct(principal.companyId(), id, principal.accountId()));
  }

  @GetMapping("/{id}/movements")
  public ResponseEntity<PageResponse<InventoryMovementResponse>> getMovements(
      @PathVariable UUID id,
      @PageableDefault(size = 20, sort = "occurredAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !MOVEMENT_SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported movement sort property: " + property);
            });
    return ResponseEntity.ok(
        PageResponse.from(productService.getMovements(principal.companyId(), id, pageable)));
  }

  @PostMapping("/{id}/movements")
  public ResponseEntity<InventoryMovementResponse> createMovement(
      @PathVariable UUID id,
      @Valid @RequestBody InventoryMovementRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    InventoryMovementResponse created =
        productService.createMovement(principal.companyId(), id, request, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PostMapping("/invoice-lines")
  public ResponseEntity<java.util.List<InvoiceLineItemResponse>> importInvoiceLines(
      @Valid @RequestBody InvoiceLineBatchImportRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    java.util.List<InvoiceLineItemResponse> imported =
        productService.importInvoiceLines(principal.companyId(), request, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(imported);
  }

  @GetMapping("/{id}/invoice-lines")
  public ResponseEntity<PageResponse<InvoiceLineItemResponse>> getInvoiceLines(
      @PathVariable UUID id,
      @PageableDefault(size = 20, sort = "importedAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !INVOICE_LINE_SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException(
                  "Unsupported invoice line sort property: " + property);
            });
    return ResponseEntity.ok(
        PageResponse.from(productService.getInvoiceLines(principal.companyId(), id, pageable)));
  }
}
