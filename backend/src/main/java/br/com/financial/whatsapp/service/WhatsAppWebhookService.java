package br.com.financial.whatsapp.service;

import br.com.financial.common.exception.ForbiddenException;
import br.com.financial.common.exception.UnauthorizedException;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.notification.service.NotificationService;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderDelivery;
import br.com.financial.reminder.repository.ReminderDeliveryRepository;
import br.com.financial.reminder.repository.ReminderRepository;
import br.com.financial.whatsapp.entity.WebhookEvent;
import br.com.financial.whatsapp.entity.WebhookProcessingStatus;
import br.com.financial.whatsapp.entity.WhatsAppIntegration;
import br.com.financial.whatsapp.repository.WebhookEventRepository;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.security.WhatsAppSignatureValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class WhatsAppWebhookService {

  private final WhatsAppSignatureValidator signatureValidator;
  private final WhatsAppIntegrationRepository whatsAppIntegrationRepository;
  private final WebhookEventRepository webhookEventRepository;
  private final ReminderRepository reminderRepository;
  private final ReminderDeliveryRepository reminderDeliveryRepository;
  private final NotificationService notificationService;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public String verifyWebhook(String mode, String verifyToken, String challenge) {
    if (!"subscribe".equals(mode) || !signatureValidator.isVerifyTokenValid(verifyToken)) {
      throw new ForbiddenException("Invalid WhatsApp webhook verification token or mode");
    }
    return challenge == null ? "" : challenge;
  }

  @Transactional
  public void processWebhookEvent(String signatureHeader, String rawPayload) {
    if (!signatureValidator.isSignatureValid(rawPayload, signatureHeader)) {
      throw new UnauthorizedException("Invalid WhatsApp webhook signature");
    }

    JsonNode root;
    try {
      root = objectMapper.readTree(rawPayload);
    } catch (RuntimeException ex) {
      log.warn("Malformed WhatsApp webhook JSON payload");
      return;
    }

    JsonNode entries = root.path("entry");
    if (!entries.isArray()) {
      return;
    }

    for (JsonNode entry : entries) {
      JsonNode changes = entry.path("changes");
      if (!changes.isArray()) {
        continue;
      }
      for (JsonNode change : changes) {
        JsonNode value = change.path("value");
        String phoneNumberId = readText(value.path("metadata").path("phone_number_id"));
        UUID companyId =
            StringUtils.hasText(phoneNumberId)
                ? whatsAppIntegrationRepository
                    .findByPhoneNumberId(phoneNumberId)
                    .map(WhatsAppIntegration::getCompanyId)
                    .orElse(null)
                : null;

        JsonNode statuses = value.path("statuses");
        if (!statuses.isArray()) {
          continue;
        }
        for (JsonNode statusNode : statuses) {
          handleStatusEvent(companyId, statusNode, rawPayload);
        }
      }
    }
  }

  private void handleStatusEvent(UUID companyId, JsonNode statusNode, String rawPayload) {
    String externalMessageId = readText(statusNode.path("id"));
    String statusValue = readText(statusNode.path("status"));
    String timestamp = readText(statusNode.path("timestamp"));

    if (!StringUtils.hasText(externalMessageId) || !StringUtils.hasText(statusValue)) {
      return;
    }

    String eventKey =
        "WA:"
            + externalMessageId
            + ":"
            + statusValue.toLowerCase()
            + ":"
            + (StringUtils.hasText(timestamp) ? timestamp : "0");
    if (webhookEventRepository.existsByEventKey(eventKey)) {
      return;
    }

    Instant now = Instant.now(clock);
    WebhookEvent event = new WebhookEvent();
    event.setCompanyId(companyId);
    event.setEventKey(eventKey);
    event.setProviderName("WHATSAPP_CLOUD");
    event.setEventType("MESSAGE_STATUS_" + statusValue.toUpperCase());
    event.setExternalMessageId(externalMessageId);
    event.setPayload(rawPayload);
    event.setProcessingStatus(WebhookProcessingStatus.RECEIVED);
    event = webhookEventRepository.saveAndFlush(event);

    if (companyId == null) {
      event.setProcessingStatus(WebhookProcessingStatus.IGNORED);
      event.setProcessedAt(now);
      webhookEventRepository.save(event);
      return;
    }

    try {
      Optional<Reminder> optionalReminder =
          reminderRepository.findByCompanyIdAndExternalMessageId(companyId, externalMessageId);
      if (optionalReminder.isEmpty()) {
        event.setProcessingStatus(WebhookProcessingStatus.IGNORED);
        event.setProcessedAt(now);
        webhookEventRepository.save(event);
        return;
      }

      Reminder reminder = optionalReminder.get();
      switch (statusValue.toLowerCase()) {
        case "delivered" -> {
          if (reminder.getStatus() == NotificationStatus.SENT) {
            notificationService.updateDeliveryStatus(
                companyId, reminder.getId(), NotificationStatus.DELIVERED);
          }
        }
        case "read" -> {
          if (reminder.getStatus() == NotificationStatus.SENT
              || reminder.getStatus() == NotificationStatus.DELIVERED) {
            notificationService.updateDeliveryStatus(
                companyId, reminder.getId(), NotificationStatus.READ);
          }
        }
        case "failed" -> applyWebhookFailure(companyId, reminder, statusNode);
        case "sent" -> {
          // Already recorded as SENT upon outbound API acceptance.
        }
        default -> {
          event.setProcessingStatus(WebhookProcessingStatus.IGNORED);
          event.setProcessedAt(now);
          webhookEventRepository.save(event);
          return;
        }
      }

      event.setProcessingStatus(WebhookProcessingStatus.PROCESSED);
      event.setProcessedAt(now);
      webhookEventRepository.save(event);
    } catch (RuntimeException ex) {
      log.error("Failed processing webhook event {}", eventKey, ex);
      event.setProcessingStatus(WebhookProcessingStatus.FAILED);
      event.setErrorMessage(ex.getMessage());
      event.setProcessedAt(now);
      webhookEventRepository.save(event);
    }
  }

  private void applyWebhookFailure(UUID companyId, Reminder reminder, JsonNode statusNode) {
    String errorMessage = extractWebhookError(statusNode);
    reminder.setStatus(NotificationStatus.FAILED);
    reminder.setErrorMessage(errorMessage);
    reminder.setNextRetryAt(null);
    reminderRepository.save(reminder);

    Optional<ReminderDelivery> deliveryOpt =
        reminderDeliveryRepository.findByCompanyIdAndExternalMessageId(
            companyId, reminder.getExternalMessageId());
    if (deliveryOpt.isPresent()) {
      ReminderDelivery delivery = deliveryOpt.get();
      delivery.setStatus(NotificationStatus.FAILED);
      delivery.setErrorMessage(errorMessage);
      reminderDeliveryRepository.save(delivery);
    }
  }

  private static String extractWebhookError(JsonNode statusNode) {
    JsonNode errors = statusNode.path("errors");
    if (errors.isArray() && !errors.isEmpty()) {
      JsonNode first = errors.get(0);
      String message = readText(first.path("message"));
      if (StringUtils.hasText(message)) {
        return message;
      }
      String title = readText(first.path("title"));
      if (StringUtils.hasText(title)) {
        return title;
      }
    }
    return "Delivery failed via WhatsApp webhook";
  }

  private static String readText(JsonNode node) {
    return node.isString() ? node.asString() : (node.isNumber() ? node.asString() : null);
  }
}
