package br.com.financial.account;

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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("accountNumber", "balance", "createdAt");

  private final AccountService accountService;

  public AccountController(AccountService accountService) {
    this.accountService = accountService;
  }

  @GetMapping
  public ResponseEntity<PageResponse<AccountResponseDto>> getAccounts(
      @RequestParam(required = false) String accountNumber,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    pageable.getSort().stream()
        .map(order -> order.getProperty())
        .filter(property -> !SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported sort property: " + property);
            });
    Page<AccountResponseDto> accounts =
        accountService.getAccounts(accountNumber, pageable, accountOwnerId(authentication));
    return ResponseEntity.ok(PageResponse.from(accounts));
  }

  // POST /api/v1/accounts -> 201 Created
  @PostMapping
  public ResponseEntity<AccountResponseDto> createAccount(
      @Valid @RequestBody AccountRequestDto request, Authentication authentication) {
    AccountResponseDto createdAccount =
        accountService.createAccount(request, UUID.fromString(authentication.getName()));

    // Build the Location header pointing to the newly created resource
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(createdAccount.getId())
            .toUri();

    return ResponseEntity.created(location).body(createdAccount);
  }

  // GET /api/v1/accounts/{id} -> 200 OK
  @GetMapping("/{id}")
  public ResponseEntity<AccountResponseDto> getAccount(
      @PathVariable UUID id, Authentication authentication) {
    // If not found, the service throws ResourceNotFoundException -> Handled as 404
    AccountResponseDto account = accountService.getAccountById(id, accountOwnerId(authentication));
    return ResponseEntity.ok(account);
  }

  // PUT /api/v1/accounts/{id} -> 200 OK
  @PutMapping("/{id}")
  public ResponseEntity<AccountResponseDto> updateAccount(
      @PathVariable UUID id,
      @Valid @RequestBody AccountRequestDto request,
      Authentication authentication) {

    AccountResponseDto updatedAccount =
        accountService.updateAccount(id, request, UUID.fromString(authentication.getName()));
    return ResponseEntity.ok(updatedAccount);
  }

  // DELETE /api/v1/accounts/{id} -> 204 No Content
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deleteAccount(@PathVariable UUID id, Authentication authentication) {
    accountService.deleteAccount(id, UUID.fromString(authentication.getName()));
    return ResponseEntity.noContent().build();
  }

  private UUID accountOwnerId(Authentication authentication) {
    boolean privileged =
        authentication.getAuthorities().stream()
            .anyMatch(
                authority ->
                    authority.getAuthority().equals("ROLE_ADMINISTRATOR")
                        || authority.getAuthority().equals("ROLE_SUPERUSER"));
    return privileged ? null : UUID.fromString(authentication.getName());
  }
}
