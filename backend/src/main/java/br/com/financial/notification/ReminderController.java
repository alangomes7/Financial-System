package br.com.financial.notification;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.expense.AttachmentDownload;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/reminders")
@PreAuthorize("hasRole('COMPANY')")
public class ReminderController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("createdAt", "scheduledAt", "sentAt", "status");

  private final ReminderService reminderService;
  private final PrincipalResolver principalResolver;

  public ReminderController(ReminderService reminderService, PrincipalResolver principalResolver) {
    this.reminderService = reminderService;
    this.principalResolver = principalResolver;
  }

  @GetMapping("/config")
  public ResponseEntity<ReminderConfigResponse> config(Authentication authentication) {
    principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(reminderService.getConfig());
  }

  @GetMapping("/compose")
  public ResponseEntity<ReminderComposeContextResponse> compose(
      @RequestParam UUID saleId,
      @RequestParam(required = false) UUID receivableId,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        reminderService.composeContext(principal.companyId(), saleId, receivableId));
  }

  @GetMapping
  public ResponseEntity<PageResponse<ReminderResponse>> history(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) UUID receivableId,
      @RequestParam(required = false) NotificationChannel channel,
      @RequestParam(required = false) ReminderStatus status,
      @RequestParam(required = false) String search,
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

    Page<ReminderResponse> page =
        reminderService.searchHistory(
            principal.companyId(),
            customerId,
            saleId,
            receivableId,
            channel,
            status,
            search,
            pageable);
    return ResponseEntity.ok(PageResponse.from(page));
  }

  @GetMapping("/{id}")
  public ResponseEntity<ReminderResponse> getReminder(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(reminderService.getReminder(principal.companyId(), id));
  }

  @PostMapping(value = "/whatsapp", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ReminderResponse> createWhatsAppReminder(
      @RequestParam UUID saleId,
      @RequestParam(required = false) UUID receivableId,
      @RequestParam String message,
      @RequestParam(defaultValue = "true") boolean sendNow,
      @RequestParam(value = "files", required = false) List<MultipartFile> files,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    ReminderResponse created =
        reminderService.createAndOptionallySendWhatsAppReminder(
            principal.companyId(),
            saleId,
            receivableId,
            message,
            sendNow,
            files,
            principal.accountId());
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PostMapping("/{id}/send")
  public ResponseEntity<ReminderResponse> sendExisting(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        reminderService.sendExistingWhatsAppReminder(
            principal.companyId(), id, principal.accountId()));
  }

  @GetMapping("/{id}/attachments/{attachmentId}/download")
  public ResponseEntity<byte[]> downloadAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    AttachmentDownload download =
        reminderService.downloadAttachment(principal.companyId(), id, attachmentId);
    ContentDisposition disposition =
        ContentDisposition.inline()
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
  public ResponseEntity<Void> deleteDraftAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    reminderService.deleteDraftAttachment(
        principal.companyId(), id, attachmentId, principal.accountId());
    return ResponseEntity.noContent().build();
  }
}
