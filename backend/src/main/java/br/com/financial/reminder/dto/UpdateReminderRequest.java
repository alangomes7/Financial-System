package br.com.financial.reminder.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record UpdateReminderRequest(
    @NotBlank(message = "Message is required") @Size(max = 4000) String message,
    Instant scheduledAt,
    List<@Valid ReminderAttachmentRequest> attachments) {}
