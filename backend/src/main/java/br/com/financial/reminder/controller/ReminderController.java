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
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reminders")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class ReminderController {

  private final ReminderService reminderService;

  @PostMapping
  public ResponseEntity<ReminderResponse> createReminder(
      @Valid @RequestBody CreateReminderRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reminderService.createReminder(request));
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
