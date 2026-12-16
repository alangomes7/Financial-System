package br.com.financial.notification.dto;

import br.com.financial.notification.entity.NotificationChannel;
import java.util.List;
import java.util.UUID;

public record NotificationRequest(
    UUID companyId,
    UUID reminderId,
    NotificationChannel channel,
    String recipientName,
    String recipientContact,
    String message,
    List<NotificationAttachmentDto> attachments) {}
