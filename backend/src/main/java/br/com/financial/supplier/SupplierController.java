package br.com.financial.supplier;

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
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/suppliers")
public class SupplierController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("legalName", "tradeName", "taxDocument", "createdAt", "updatedAt");

  private final SupplierService supplierService;

  public SupplierController(SupplierService supplierService) {
    this.supplierService = supplierService;
  }

  @GetMapping
  public ResponseEntity<PageResponse<SupplierResponse>> getSuppliers(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) Boolean active,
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

    Page<SupplierResponse> suppliers = supplierService.getSuppliers(search, active, pageable);
    return ResponseEntity.ok(PageResponse.from(suppliers));
  }

  @PostMapping
  public ResponseEntity<SupplierResponse> createSupplier(
      @Valid @RequestBody SupplierRequest request, Authentication authentication) {
    SupplierResponse created =
        supplierService.createSupplier(request, UUID.fromString(authentication.getName()));
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<SupplierResponse> getSupplier(@PathVariable UUID id) {
    return ResponseEntity.ok(supplierService.getSupplierById(id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<SupplierResponse> updateSupplier(
      @PathVariable UUID id,
      @Valid @RequestBody SupplierRequest request,
      Authentication authentication) {
    return ResponseEntity.ok(
        supplierService.updateSupplier(id, request, UUID.fromString(authentication.getName())));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<SupplierResponse> deactivateSupplier(
      @PathVariable UUID id, Authentication authentication) {
    return ResponseEntity.ok(
        supplierService.deactivateSupplier(id, UUID.fromString(authentication.getName())));
  }
}
