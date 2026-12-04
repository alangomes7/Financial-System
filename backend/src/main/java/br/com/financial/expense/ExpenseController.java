package br.com.financial.expense;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.sale.ReasonRequest;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/finance/expenses")
@PreAuthorize("hasRole('COMPANY')")
public class ExpenseController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("issueDate", "dueDate", "amount", "totalAmount", "status", "createdAt");

  private final ExpenseService expenseService;
  private final PrincipalResolver principalResolver;

  public ExpenseController(ExpenseService expenseService, PrincipalResolver principalResolver) {
    this.expenseService = expenseService;
    this.principalResolver = principalResolver;
  }

  @GetMapping
  public ResponseEntity<PageResponse<ExpenseResponse>> getExpenses(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) UUID categoryId,
      @RequestParam(required = false) UUID supplierId,
      @RequestParam(required = false) ExpenseStatus status,
      @RequestParam(required = false) Boolean recurring,
      @RequestParam(required = false) LocalDate issueFrom,
      @RequestParam(required = false) LocalDate issueTo,
      @PageableDefault(size = 20, sort = "issueDate", direction = Sort.Direction.DESC)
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

    Page<ExpenseResponse> page =
        expenseService.getExpenses(
            principal.companyId(),
            search,
            categoryId,
            supplierId,
            status,
            recurring,
            issueFrom,
            issueTo,
            pageable);
    return ResponseEntity.ok(PageResponse.from(page));
  }

  @PostMapping
  public ResponseEntity<ExpenseResponse> createExpense(
      @Valid @RequestBody ExpenseCreateRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    ExpenseResponse created =
        expenseService.createExpense(principal.companyId(), request, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<ExpenseResponse> getExpense(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(expenseService.getExpenseById(principal.companyId(), id));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<ExpenseResponse> cancelExpense(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        expenseService.cancelExpense(principal.companyId(), id, request, principal.accountId()));
  }

  @GetMapping("/{id}/attachments")
  public ResponseEntity<List<ExpenseAttachmentResponse>> listAttachments(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(expenseService.listAttachments(principal.companyId(), id));
  }

  @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ExpenseAttachmentResponse> uploadAttachment(
      @PathVariable UUID id,
      @RequestParam("file") MultipartFile file,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    ExpenseAttachmentResponse uploaded =
        expenseService.uploadAttachment(principal.companyId(), id, file, principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
  }

  @GetMapping("/{id}/attachments/{attachmentId}/download")
  public ResponseEntity<byte[]> downloadAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    AttachmentDownload download =
        expenseService.downloadAttachment(principal.companyId(), id, attachmentId);
    ContentDisposition disposition =
        ContentDisposition.attachment()
            .filename(download.originalFilename(), StandardCharsets.UTF_8)
            .build();
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .header("X-Content-Type-Options", "nosniff")
        .contentType(MediaType.parseMediaType(download.contentType()))
        .contentLength(download.fileSize())
        .body(download.content());
  }

  @DeleteMapping("/{id}/attachments/{attachmentId}")
  public ResponseEntity<Void> deleteAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    expenseService.deleteAttachment(principal.companyId(), id, attachmentId, principal.accountId());
    return ResponseEntity.noContent().build();
  }
}
