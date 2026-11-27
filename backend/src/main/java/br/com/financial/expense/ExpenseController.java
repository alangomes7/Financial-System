package br.com.financial.expense;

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
public class ExpenseController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("issueDate", "dueDate", "amount", "totalAmount", "status", "createdAt");

  private final ExpenseService expenseService;

  public ExpenseController(ExpenseService expenseService) {
    this.expenseService = expenseService;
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
          Pageable pageable) {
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
            search, categoryId, supplierId, status, recurring, issueFrom, issueTo, pageable);
    return ResponseEntity.ok(PageResponse.from(page));
  }

  @PostMapping
  public ResponseEntity<ExpenseResponse> createExpense(
      @Valid @RequestBody ExpenseCreateRequest request, Authentication authentication) {
    ExpenseResponse created =
        expenseService.createExpense(request, UUID.fromString(authentication.getName()));
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @GetMapping("/{id}")
  public ResponseEntity<ExpenseResponse> getExpense(@PathVariable UUID id) {
    return ResponseEntity.ok(expenseService.getExpenseById(id));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<ExpenseResponse> cancelExpense(
      @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest request,
      Authentication authentication) {
    return ResponseEntity.ok(
        expenseService.cancelExpense(id, request, UUID.fromString(authentication.getName())));
  }

  @GetMapping("/{id}/attachments")
  public ResponseEntity<List<ExpenseAttachmentResponse>> listAttachments(@PathVariable UUID id) {
    return ResponseEntity.ok(expenseService.listAttachments(id));
  }

  @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ExpenseAttachmentResponse> uploadAttachment(
      @PathVariable UUID id,
      @RequestParam("file") MultipartFile file,
      Authentication authentication) {
    ExpenseAttachmentResponse uploaded =
        expenseService.uploadAttachment(id, file, UUID.fromString(authentication.getName()));
    return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
  }

  @GetMapping("/{id}/attachments/{attachmentId}/download")
  public ResponseEntity<byte[]> downloadAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId) {
    AttachmentDownload download = expenseService.downloadAttachment(id, attachmentId);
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
    expenseService.deleteAttachment(id, attachmentId, UUID.fromString(authentication.getName()));
    return ResponseEntity.noContent().build();
  }
}
