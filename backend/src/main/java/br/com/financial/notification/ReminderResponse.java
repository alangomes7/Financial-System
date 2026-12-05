package br.com.financial.notification;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReminderResponse(
    UUID id,
    UUID saleId,
    UUID receivableId,
    Integer installmentNumber,
    Integer installmentCount,
    LocalDate installmentDueDate,
    UUID customerId,
    String customerName,
    String recipientPhone,
    NotificationChannel channel,
    ReminderStatus status,
    String messageContent,
    Instant scheduledAt,
    Instant sentAt,
    int attemptCount,
    Instant nextAttemptAt,
    String providerMessageId,
    String lastError,
    String deduplicationKey,
    List<ReminderAttachmentResponse> attachments,
    List<DeliveryAttemptResponse> deliveryAttempts,
    Instant createdAt,
    Instant updatedAt) {
  public record DeliveryAttemptResponse(
      UUID id,
      Instant attemptedAt,
      ReminderStatus status,
      int attemptNumber,
      String providerMessageId,
      String providerResponse,
      String failureReason) {}
}
