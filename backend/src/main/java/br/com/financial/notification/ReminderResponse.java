package br.com.financial.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReminderResponse(
    UUID id,
    UUID receivableId,
    UUID customerId,
    String customerName,
    NotificationChannel channel,
    ReminderStatus status,
    Instant scheduledAt,
    int attemptCount,
    Instant nextAttemptAt,
    String providerMessageId,
    String lastError,
    String deduplicationKey,
    List<DeliveryAttemptResponse> deliveryAttempts) {
  public record DeliveryAttemptResponse(
      UUID id,
      Instant attemptedAt,
      ReminderStatus status,
      int attemptNumber,
      String providerMessageId,
      String providerResponse,
      String failureReason) {}
}
