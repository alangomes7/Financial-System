package br.com.financial.payment;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentMethod;
import br.com.financial.sale.PaymentStatus;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/payments")
@PreAuthorize("hasRole('COMPANY')")
public class PaymentController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("paymentDate", "amount", "direction", "method", "status", "createdAt");

  private final PaymentService paymentService;
  private final PrincipalResolver principalResolver;

  public PaymentController(PaymentService paymentService, PrincipalResolver principalResolver) {
    this.paymentService = paymentService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<PaymentResponse>> getPayments(
      @RequestParam(required = false) PaymentDirection direction,
      @RequestParam(required = false) PaymentStatus status,
      @RequestParam(required = false) PaymentMethod method,
      @RequestParam(required = false) UUID cashAccountId,
      @RequestParam(required = false) Boolean refund,
      @RequestParam(required = false) LocalDate dateFrom,
      @RequestParam(required = false) LocalDate dateTo,
      @PageableDefault(size = 20, sort = "paymentDate", direction = Sort.Direction.DESC)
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

    Page<PaymentResponse> page =
        paymentService.getPayments(
            principal.companyId(),
            direction,
            status,
            method,
            cashAccountId,
            refund,
            dateFrom,
            dateTo,
            pageable);
    return ResponseEntity.ok(PageResponse.from(page));
  }

  @GetMapping("/{id}")
  public ResponseEntity<PaymentResponse> getPayment(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(paymentService.getPaymentById(principal.companyId(), id));
  }

  @PostMapping
  public ResponseEntity<PaymentResponse> postPayment(
      @Valid @RequestBody PaymentPostRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    PaymentResponse created =
        paymentService.postPayment(
            principal.companyId(), request, idempotencyKey, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PostMapping("/{id}/reverse")
  public ResponseEntity<PaymentResponse> reversePayment(
      @PathVariable UUID id,
      @Valid @RequestBody PaymentReversalRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        paymentService.reversePayment(
            principal.companyId(), id, request, idempotencyKey, principal.accountId()));
  }

  @PostMapping("/{id}/refund")
  public ResponseEntity<PaymentResponse> refundPayment(
      @PathVariable UUID id,
      @Valid @RequestBody PaymentRefundRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    PaymentResponse refunded =
        paymentService.refundPayment(
            principal.companyId(), id, request, idempotencyKey, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(refunded);
  }
}
