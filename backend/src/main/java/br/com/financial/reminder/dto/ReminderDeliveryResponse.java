package br.com.financial.reminder.dto;

import br.com.financial.notification.entity.NotificationStatus;
import java.time.Instant;
import java.util.UUID;

public record ReminderDeliveryResponse(
    UUID id,
    Integer attemptNumber,
    String providerName,
    NotificationStatus status,
    String externalMessageId,
    String providerResponse,
    String errorMessage,
    boolean retryable,
    Instant attemptedAt,
    Instant deliveredAt,
    Instant readAt) {}
