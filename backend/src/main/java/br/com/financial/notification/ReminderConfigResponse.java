package br.com.financial.notification;

import java.util.List;

public record ReminderConfigResponse(
    boolean whatsappConfigured,
    long maxAttachmentSizeBytes,
    int maxAttachmentsPerReminder,
    List<String> allowedContentTypes) {}
