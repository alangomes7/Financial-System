package br.com.financial.reminder.mapper;

import br.com.financial.reminder.dto.ReminderAttachmentResponse;
import br.com.financial.reminder.dto.ReminderDeliveryResponse;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderAttachment;
import br.com.financial.reminder.entity.ReminderDelivery;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ReminderMapper {

  public ReminderAttachmentResponse toAttachmentResponse(ReminderAttachment attachment) {
    String resolvedUrl =
        StringUtils.hasText(attachment.getStorageKey())
            ? "/api/reminders/"
                + attachment.getReminderId()
                + "/attachments/"
                + attachment.getId()
                + "/content"
            : attachment.getFileUrl();
    return new ReminderAttachmentResponse(
        attachment.getId(),
        attachment.getFileName(),
        resolvedUrl,
        attachment.getFileType(),
        attachment.getFileSize(),
        attachment.getCreatedAt());
  }

  public ReminderDeliveryResponse toDeliveryResponse(ReminderDelivery delivery) {
    return new ReminderDeliveryResponse(
        delivery.getId(),
        delivery.getAttemptNumber(),
        delivery.getProviderName(),
        delivery.getStatus(),
        delivery.getExternalMessageId(),
        delivery.getProviderResponse(),
        delivery.getErrorMessage(),
        delivery.isRetryable(),
        delivery.getAttemptedAt(),
        delivery.getDeliveredAt(),
        delivery.getReadAt());
  }

  public ReminderResponse toResponse(
      Reminder reminder,
      List<ReminderAttachment> attachments,
      List<ReminderDelivery> deliveries) {
    return new ReminderResponse(
        reminder.getId(),
        reminder.getCustomerId(),
        reminder.getInstallmentId(),
        reminder.getChannel(),
        reminder.getChannel().isExternal(),
        reminder.getTriggerType(),
        reminder.getStatus(),
        reminder.getMessage(),
        reminder.getScheduledAt(),
        reminder.getSentAt(),
        reminder.getDeliveredAt(),
        reminder.getReadAt(),
        reminder.getCancelledAt(),
        reminder.getExternalMessageId(),
        reminder.getErrorMessage(),
        reminder.getRetryCount(),
        reminder.getMaxRetries(),
        reminder.getNextRetryAt(),
        reminder.getCreatedAt(),
        reminder.getUpdatedAt(),
        attachments.stream().map(this::toAttachmentResponse).toList(),
        deliveries.stream().map(this::toDeliveryResponse).toList());
  }
}
