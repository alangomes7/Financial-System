package br.com.financial.reminder.dto;

import br.com.financial.notification.entity.NotificationChannel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CreateReminderRequest(
    @NotNull(message = "Customer ID is required") UUID customerId,
    UUID installmentId,
    NotificationChannel channel,
    @NotBlank(message = "Message is required") @Size(max = 4000) String message,
    Instant scheduledAt,
    List<@Valid ReminderAttachmentRequest> attachments,
    boolean sendImmediately) {}
