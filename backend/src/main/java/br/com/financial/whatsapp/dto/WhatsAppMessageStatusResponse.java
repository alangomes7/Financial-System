package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WhatsAppMessageStatusResponse(
    UUID messageId,
    WhatsAppMessageStatus status,
    String providerMessageId,
    String errorMessage,
    int retryCount,
    Instant nextAttemptAt,
    boolean ambiguousOutcome,
    Instant sentAt,
    Instant deliveredAt,
    Instant readAt,
    Instant failedAt,
    List<WhatsAppMessageStatusEventResponse> history) {

  public static WhatsAppMessageStatusResponse from(
      WhatsAppMessageEntity entity, List<WhatsAppMessageStatusEventResponse> history) {
    return new WhatsAppMessageStatusResponse(
        entity.getId(),
        entity.getStatus(),
        entity.getProviderMessageId(),
        entity.getErrorMessage(),
        entity.getRetryCount(),
        entity.getNextAttemptAt(),
        entity.isAmbiguousOutcome(),
        entity.getSentAt(),
        entity.getDeliveredAt(),
        entity.getReadAt(),
        entity.getFailedAt(),
        history);
  }
}
