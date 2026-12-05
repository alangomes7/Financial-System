package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppMediaEntity;
import java.time.Instant;
import java.util.UUID;

public record WhatsAppMediaResponse(
    UUID id,
    String originalFilename,
    String contentType,
    long fileSize,
    String providerMediaId,
    Instant createdAt) {

  public static WhatsAppMediaResponse from(WhatsAppMediaEntity entity) {
    if (entity == null) {
      return null;
    }
    return new WhatsAppMediaResponse(
        entity.getId(),
        entity.getOriginalFilename(),
        entity.getContentType(),
        entity.getFileSize(),
        entity.getProviderMediaId(),
        entity.getCreatedAt());
  }
}
