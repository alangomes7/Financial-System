package br.com.financial.notification.dto;

public record NotificationAttachmentDto(
    String fileName, String fileUrl, String fileType, Long fileSize, String storageKey) {

  public NotificationAttachmentDto(
      String fileName, String fileUrl, String fileType, Long fileSize) {
    this(fileName, fileUrl, fileType, fileSize, null);
  }
}
