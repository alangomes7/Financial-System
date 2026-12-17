package br.com.financial.reminder.dto;

import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.reminder.entity.ReminderTriggerType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReminderResponse(
    UUID id,
    UUID customerId,
    UUID installmentId,
    NotificationChannel channel,
    boolean external,
    ReminderTriggerType triggerType,
    NotificationStatus status,
    String message,
    Instant scheduledAt,
    Instant sentAt,
    Instant deliveredAt,
    Instant readAt,
    Instant cancelledAt,
    String externalMessageId,
    String errorMessage,
    Integer retryCount,
    Integer maxRetries,
    Instant nextRetryAt,
    Instant createdAt,
    Instant updatedAt,
    List<ReminderAttachmentResponse> attachments,
    List<ReminderDeliveryResponse> deliveries) {}
