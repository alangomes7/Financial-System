package br.com.financial.notification;

import java.time.Instant;
import java.util.UUID;

public record ReminderAttachmentResponse(
    UUID id,
    UUID reminderId,
    String originalFilename,
    String contentType,
    long fileSize,
    String whatsappMediaId,
    String whatsappMessageId,
    UUID uploadedBy,
    Instant createdAt) {

  public static ReminderAttachmentResponse from(ReminderAttachmentModel model) {
    return new ReminderAttachmentResponse(
        model.getId(),
        model.getReminder().getId(),
        model.getOriginalFilename(),
        model.getContentType(),
        model.getFileSize(),
        model.getWhatsappMediaId(),
        model.getWhatsappMessageId(),
        model.getUploadedBy(),
        model.getCreatedAt());
  }
}
