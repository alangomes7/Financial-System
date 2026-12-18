package br.com.financial.reminder.controller;

import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.reminder.dto.AutomaticReminderGenerationResponse;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.MarkReminderSentRequest;
import br.com.financial.reminder.dto.ReminderDeliveryResponse;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.dto.UpdateReminderRequest;
import br.com.financial.reminder.entity.ReminderTriggerType;
import br.com.financial.reminder.service.ReminderService;
import br.com.financial.reminder.service.ReminderService.AttachmentContentDownload;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/reminders")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class ReminderController {

  private final ReminderService reminderService;

  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ReminderResponse> createReminder(
      @Valid @RequestBody CreateReminderRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reminderService.createReminder(request));
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ReminderResponse> createReminderWithFiles(
      @RequestPart("request") @Valid CreateReminderRequest request,
      @RequestPart(value = "files", required = false) List<MultipartFile> files) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reminderService.createReminderWithFiles(request, files));
  }

  @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ReminderResponse> uploadAttachments(
      @PathVariable UUID id, @RequestPart("files") List<MultipartFile> files) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reminderService.uploadAttachments(id, files));
  }

  @DeleteMapping("/{id}/attachments/{attachmentId}")
  public ResponseEntity<ReminderResponse> deleteAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId) {
    return ResponseEntity.ok(reminderService.deleteAttachment(id, attachmentId));
  }

  @GetMapping("/{id}/attachments/{attachmentId}/content")
  public ResponseEntity<Resource> getAttachmentContent(
      @PathVariable UUID id,
      @PathVariable UUID attachmentId,
      @RequestParam(defaultValue = "false") boolean download) {
    AttachmentContentDownload content =
        reminderService.loadAttachmentContent(id, attachmentId);
    ContentDisposition disposition =
        (download ? ContentDisposition.attachment() : ContentDisposition.inline())
            .filename(content.fileName(), StandardCharsets.UTF_8)
            .build();
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(content.contentType()))
        .contentLength(content.fileSize())
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .body(content.resource());
  }

  @GetMapping
  public ResponseEntity<List<ReminderResponse>> listReminders(
      @RequestParam(required = false) NotificationStatus status,
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) UUID installmentId,
      @RequestParam(required = false) ReminderTriggerType triggerType,
      @RequestParam(required = false) NotificationChannel channel,
      @RequestParam(required = false) Boolean externalOnly) {
    return ResponseEntity.ok(
        reminderService.listReminders(
            status, customerId, installmentId, triggerType, channel, externalOnly));
  }

  @GetMapping("/{id}")
  public ResponseEntity<ReminderResponse> getReminder(@PathVariable UUID id) {
    return ResponseEntity.ok(reminderService.getReminder(id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<ReminderResponse> updateReminder(
      @PathVariable UUID id, @Valid @RequestBody UpdateReminderRequest request) {
    return ResponseEntity.ok(reminderService.updateReminder(id, request));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<ReminderResponse> cancelReminder(@PathVariable UUID id) {
    return ResponseEntity.ok(reminderService.cancelReminder(id));
  }

  @PostMapping("/{id}/send")
  public ResponseEntity<ReminderResponse> sendReminderNow(@PathVariable UUID id) {
    return ResponseEntity.ok(reminderService.sendReminderNow(id));
  }

  @PostMapping("/{id}/mark-sent")
  public ResponseEntity<ReminderResponse> markReminderAsSent(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) MarkReminderSentRequest request) {
    return ResponseEntity.ok(reminderService.markReminderAsSent(id, request));
  }

  @GetMapping("/{id}/deliveries")
  public ResponseEntity<List<ReminderDeliveryResponse>> listDeliveries(@PathVariable UUID id) {
    return ResponseEntity.ok(reminderService.listDeliveries(id));
  }

  @PostMapping("/generate-automatic")
  public ResponseEntity<AutomaticReminderGenerationResponse> generateAutomaticReminders() {
    int count = reminderService.generateAutomaticRemindersForCurrentCompany();
    return ResponseEntity.ok(new AutomaticReminderGenerationResponse(count));
  }
}
