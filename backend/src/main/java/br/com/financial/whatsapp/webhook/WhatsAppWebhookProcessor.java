package br.com.financial.whatsapp.webhook;

import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatusEntity;
import br.com.financial.whatsapp.entity.WhatsAppWebhookEventEntity;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageStatusRepository;
import br.com.financial.whatsapp.repository.WhatsAppWebhookEventRepository;
import br.com.financial.whatsapp.service.WhatsAppPolicyService;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class WhatsAppWebhookProcessor {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookProcessor.class);
  private static final int MAX_WEBHOOK_RETRIES = 5;

  private final WhatsAppWebhookEventRepository eventRepository;
  private final WhatsAppIntegrationRepository integrationRepository;
  private final WhatsAppMessageRepository messageRepository;
  private final WhatsAppMessageStatusRepository statusRepository;
  private final WhatsAppPolicyService policyService;
  private final TransactionTemplate txTemplate;
  private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

  public WhatsAppWebhookProcessor(
      WhatsAppWebhookEventRepository eventRepository,
      WhatsAppIntegrationRepository integrationRepository,
      WhatsAppMessageRepository messageRepository,
      WhatsAppMessageStatusRepository statusRepository,
      WhatsAppPolicyService policyService,
      PlatformTransactionManager transactionManager) {
    this.eventRepository = eventRepository;
    this.integrationRepository = integrationRepository;
    this.messageRepository = messageRepository;
    this.statusRepository = statusRepository;
    this.policyService = policyService;
    this.txTemplate = new TransactionTemplate(transactionManager);
  }

  @Async("whatsappTaskExecutor")
  public void processAsync(UUID eventId) {
    processEvent(eventId);
  }

  @Scheduled(fixedDelayString = "${app.whatsapp.webhook-retry-interval-ms:30000}")
  public void sweepPendingEvents() {
    List<UUID> pendingIds =
        txTemplate.execute(
            status ->
                eventRepository
                    .findPendingForProcessing(Instant.now(), PageRequest.of(0, 50))
                    .stream()
                    .map(WhatsAppWebhookEventEntity::getId)
                    .toList());
    if (pendingIds == null || pendingIds.isEmpty()) {
      return;
    }
    for (UUID eventId : pendingIds) {
      processEvent(eventId);
    }
  }

  public void processEvent(UUID eventId) {
    txTemplate.executeWithoutResult(status -> processSingleEventInTx(eventId));
  }

  private void processSingleEventInTx(UUID eventId) {
    WhatsAppWebhookEventEntity event = eventRepository.findByIdForUpdate(eventId).orElse(null);
    if (event == null || event.getProcessedAt() != null) {
      return;
    }

    try {
      Map<String, Object> root = jsonParser.parseMap(event.getPayload());
      String lastPhoneNumberId = null;
      String lastEventType = null;

      if (root.get("entry") instanceof List<?> entries) {
        for (Object entryObj : entries) {
          if (!(entryObj instanceof Map<?, ?> entry)
              || !(entry.get("changes") instanceof List<?> changes)) {
            continue;
          }
          for (Object changeObj : changes) {
            if (!(changeObj instanceof Map<?, ?> change)
                || !(change.get("value") instanceof Map<?, ?> value)) {
              continue;
            }
            String phoneNumberId = extractPhoneNumberId(value);
            if (phoneNumberId != null && !phoneNumberId.isBlank()) {
              lastPhoneNumberId = phoneNumberId;
            }
            WhatsAppIntegrationEntity integration =
                phoneNumberId == null || phoneNumberId.isBlank()
                    ? null
                    : integrationRepository
                        .findByPhoneNumberIdAndStatus(
                            phoneNumberId, WhatsAppIntegrationStatus.CONNECTED)
                        .orElse(null);

            if (value.get("statuses") instanceof List<?> statuses) {
              lastEventType = "statuses";
              if (integration != null) {
                for (Object statusObj : statuses) {
                  if (statusObj instanceof Map<?, ?> statusMap) {
                    handleStatusUpdate(integration.getCompanyId(), event.getId(), statusMap);
                  }
                }
              }
            }

            if (value.get("messages") instanceof List<?> inboundMessages) {
              lastEventType = lastEventType == null ? "messages" : "mixed";
              if (integration != null) {
                for (Object msgObj : inboundMessages) {
                  if (msgObj instanceof Map<?, ?> inboundMap) {
                    handleInboundMessage(integration.getCompanyId(), inboundMap);
                  }
                }
              }
            }
          }
        }
      }

      event.setPhoneNumberId(lastPhoneNumberId);
      event.setEventType(lastEventType);
      event.setProcessedAt(Instant.now());
      event.setProcessingError(null);
      eventRepository.save(event);
    } catch (RuntimeException ex) {
      log.warn("Failed to process WhatsApp webhook event {}: {}", eventId, ex.getMessage());
      int nextRetry = event.getRetryCount() + 1;
      event.setRetryCount(nextRetry);
      event.setProcessingError(truncate(ex.getMessage(), 990));
      if (nextRetry >= MAX_WEBHOOK_RETRIES) {
        event.setProcessedAt(Instant.now());
      } else {
        event.setNextRetryAt(Instant.now().plusSeconds(30L * (1L << Math.min(5, nextRetry - 1))));
      }
      eventRepository.save(event);
    }
  }

  private void handleStatusUpdate(UUID companyId, UUID webhookEventId, Map<?, ?> statusMap) {
    String providerMessageId = stringValue(statusMap.get("id"));
    WhatsAppMessageStatus nextStatus = mapStatus(stringValue(statusMap.get("status")));
    if (providerMessageId == null || providerMessageId.isBlank() || nextStatus == null) {
      return;
    }

    WhatsAppMessageEntity message =
        messageRepository
            .findByCompanyIdAndProviderMessageId(companyId, providerMessageId)
            .orElse(null);
    if (message == null) {
      return;
    }

    Instant providerTs = parseUnixTimestamp(statusMap.get("timestamp"));
    Instant occurredAt = providerTs != null ? providerTs : Instant.now();
    String errorDetail = extractErrorDetail(statusMap.get("errors"));

    if (!statusRepository.existsByMessageIdAndWebhookEventIdAndStatus(
        message.getId(), webhookEventId, nextStatus)) {
      WhatsAppMessageStatusEntity history = new WhatsAppMessageStatusEntity();
      history.setCompanyId(companyId);
      history.setMessageId(message.getId());
      history.setStatus(nextStatus);
      history.setOccurredAt(occurredAt);
      history.setProviderTimestamp(providerTs);
      history.setWebhookEventId(webhookEventId);
      history.setDetail(truncate(errorDetail, 990));
      statusRepository.save(history);
    }

    if (shouldTransition(message.getStatus(), nextStatus)) {
      message.setStatus(nextStatus);
      switch (nextStatus) {
        case SENT -> {
          if (message.getSentAt() == null) {
            message.setSentAt(occurredAt);
          }
        }
        case DELIVERED -> {
          if (message.getDeliveredAt() == null) {
            message.setDeliveredAt(occurredAt);
          }
        }
        case READ -> {
          if (message.getDeliveredAt() == null) {
            message.setDeliveredAt(occurredAt);
          }
          if (message.getReadAt() == null) {
            message.setReadAt(occurredAt);
          }
        }
        case FAILED -> {
          if (message.getFailedAt() == null) {
            message.setFailedAt(occurredAt);
          }
          if (errorDetail != null) {
            message.setErrorMessage(truncate(errorDetail, 990));
          }
        }
        default -> {
          // No extra timestamp
        }
      }
      messageRepository.save(message);
    }
  }

  private void handleInboundMessage(UUID companyId, Map<?, ?> inboundMap) {
    String from = stringValue(inboundMap.get("from"));
    Instant occurredAt = parseUnixTimestamp(inboundMap.get("timestamp"));
    String textBody = null;
    if (inboundMap.get("text") instanceof Map<?, ?> textMap) {
      textBody = stringValue(textMap.get("body"));
    } else if (inboundMap.get("button") instanceof Map<?, ?> buttonMap) {
      textBody = stringValue(buttonMap.get("text"));
    }
    policyService.recordInboundMessage(companyId, from, textBody, occurredAt);
  }

  private static String extractPhoneNumberId(Map<?, ?> value) {
    if (value.get("metadata") instanceof Map<?, ?> meta) {
      return stringValue(meta.get("phone_number_id"));
    }
    return null;
  }

  private static WhatsAppMessageStatus mapStatus(String raw) {
    if (raw == null) {
      return null;
    }
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "sent" -> WhatsAppMessageStatus.SENT;
      case "delivered" -> WhatsAppMessageStatus.DELIVERED;
      case "read" -> WhatsAppMessageStatus.READ;
      case "failed" -> WhatsAppMessageStatus.FAILED;
      default -> null;
    };
  }

  private static boolean shouldTransition(
      WhatsAppMessageStatus current, WhatsAppMessageStatus next) {
    if (current == next) {
      return false;
    }
    if (next == WhatsAppMessageStatus.FAILED) {
      return current != WhatsAppMessageStatus.READ;
    }
    return rank(next) > rank(current);
  }

  private static int rank(WhatsAppMessageStatus status) {
    return switch (status) {
      case QUEUED, RETRYING -> 0;
      case SENT -> 1;
      case DELIVERED -> 2;
      case READ -> 3;
      case FAILED -> -1;
    };
  }

  private static Instant parseUnixTimestamp(Object raw) {
    if (raw == null) {
      return null;
    }
    try {
      long seconds = Long.parseLong(String.valueOf(raw).trim());
      return Instant.ofEpochSecond(seconds);
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  private static String extractErrorDetail(Object raw) {
    if (raw instanceof List<?> errors
        && !errors.isEmpty()
        && errors.getFirst() instanceof Map<?, ?> error) {
      String title = stringValue(error.get("title"));
      String message = stringValue(error.get("message"));
      String code = stringValue(error.get("code"));
      StringBuilder sb = new StringBuilder();
      if (code != null && !code.isBlank()) {
        sb.append('[').append(code).append("] ");
      }
      if (title != null && !title.isBlank()) {
        sb.append(title);
      }
      if (message != null && !message.isBlank()) {
        if (!sb.isEmpty()) {
          sb.append(": ");
        }
        sb.append(message);
      }
      return sb.isEmpty() ? null : sb.toString();
    }
    return null;
  }

  private static String stringValue(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private static String truncate(String s, int max) {
    if (s == null) {
      return null;
    }
    return s.length() > max ? s.substring(0, max) : s;
  }
}
