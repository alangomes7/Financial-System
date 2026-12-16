package br.com.financial.reminder.dto;

import java.time.Instant;
import java.util.UUID;

public record ReminderAttachmentResponse(
    UUID id,
    String fileName,
    String fileUrl,
    String fileType,
    Long fileSize,
    Instant createdAt) {}
