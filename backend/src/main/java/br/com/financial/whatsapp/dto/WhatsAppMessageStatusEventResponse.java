package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatusEntity;
import java.time.Instant;
import java.util.UUID;

public record WhatsAppMessageStatusEventResponse(
    UUID id, WhatsAppMessageStatus status, Instant occurredAt, String detail, Instant createdAt) {

  public static WhatsAppMessageStatusEventResponse from(WhatsAppMessageStatusEntity entity) {
    return new WhatsAppMessageStatusEventResponse(
        entity.getId(),
        entity.getStatus(),
        entity.getOccurredAt(),
        entity.getDetail(),
        entity.getCreatedAt());
  }
}
