package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppMediaEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessagePurpose;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageType;
import java.time.Instant;
import java.util.UUID;

public record WhatsAppMessageResponse(
    UUID id,
    UUID customerId,
    String customerName,
    UUID saleId,
    String recipientPhone,
    WhatsAppMessageType messageType,
    WhatsAppMessagePurpose purpose,
    String body,
    String caption,
    String templateName,
    String templateLanguage,
    WhatsAppMessageStatus status,
    String providerMessageId,
    String idempotencyKey,
    String errorMessage,
    int retryCount,
    Instant nextAttemptAt,
    boolean ambiguousOutcome,
    WhatsAppMediaResponse media,
    Instant createdAt,
    Instant sentAt,
    Instant deliveredAt,
    Instant readAt,
    Instant failedAt) {

  public static WhatsAppMessageResponse from(
      WhatsAppMessageEntity entity, String customerName, WhatsAppMediaEntity mediaEntity) {
    return new WhatsAppMessageResponse(
        entity.getId(),
        entity.getCustomerId(),
        customerName,
        entity.getSaleId(),
        entity.getRecipientPhone(),
        entity.getMessageType(),
        entity.getPurpose(),
        entity.getBody(),
        entity.getCaption(),
        entity.getTemplateName(),
        entity.getTemplateLanguage(),
        entity.getStatus(),
        entity.getProviderMessageId(),
        entity.getIdempotencyKey(),
        entity.getErrorMessage(),
        entity.getRetryCount(),
        entity.getNextAttemptAt(),
        entity.isAmbiguousOutcome(),
        WhatsAppMediaResponse.from(mediaEntity),
        entity.getCreatedAt(),
        entity.getSentAt(),
        entity.getDeliveredAt(),
        entity.getReadAt(),
        entity.getFailedAt());
  }
}
