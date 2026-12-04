package br.com.financial.customer;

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
@RequestMapping("/api/v1/customers")
@PreAuthorize("hasRole('COMPANY')")
public class CustomerController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("colaborador", "cpf", "emailGoogleDrive", "createdAt", "updatedAt");

  private final CustomerService customerService;
  private final PrincipalResolver principalResolver;

  public CustomerController(CustomerService customerService, PrincipalResolver principalResolver) {
    this.customerService = customerService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<CustomerResponse>> getCustomers(
      @RequestParam(required = false) String search,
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

    Page<CustomerResponse> customers =
        customerService.getCustomers(principal.companyId(), search, active, pageable);
    return ResponseEntity.ok(PageResponse.from(customers));
  }

  @PostMapping
  public ResponseEntity<CustomerResponse> createCustomer(
      @Valid @RequestBody CustomerRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    CustomerResponse created =
        customerService.createCustomer(principal.companyId(), request, principal.accountId());

    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();

    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<CustomerResponse> getCustomer(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(customerService.getCustomerById(principal.companyId(), id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<CustomerResponse> updateCustomer(
      @PathVariable UUID id,
      @Valid @RequestBody CustomerRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        customerService.updateCustomer(principal.companyId(), id, request, principal.accountId()));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<CustomerResponse> deactivateCustomer(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        customerService.deactivateCustomer(principal.companyId(), id, principal.accountId()));
  }
}
