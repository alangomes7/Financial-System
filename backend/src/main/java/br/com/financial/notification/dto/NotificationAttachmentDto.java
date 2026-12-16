package br.com.financial.notification.dto;

public record NotificationAttachmentDto(
    String fileName, String fileUrl, String fileType, Long fileSize) {}
