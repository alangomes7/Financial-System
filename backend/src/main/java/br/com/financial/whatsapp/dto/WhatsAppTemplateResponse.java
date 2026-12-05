package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppTemplateEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import java.time.Instant;
import java.util.UUID;

public record WhatsAppTemplateResponse(
    UUID id,
    String providerTemplateId,
    String templateName,
    String languageCode,
    WhatsAppTemplateStatus status,
    String category,
    String bodyPreview,
    int parameterCount,
    Instant lastSyncedAt,
    Instant createdAt,
    Instant updatedAt) {

  public static WhatsAppTemplateResponse from(WhatsAppTemplateEntity entity) {
    return new WhatsAppTemplateResponse(
        entity.getId(),
        entity.getProviderTemplateId(),
        entity.getTemplateName(),
        entity.getLanguageCode(),
        entity.getStatus(),
        entity.getCategory(),
        entity.getBodyPreview(),
        entity.getParameterCount(),
        entity.getLastSyncedAt(),
        entity.getCreatedAt(),
        entity.getUpdatedAt());
  }
}
