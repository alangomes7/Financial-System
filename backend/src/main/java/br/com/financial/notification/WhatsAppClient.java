package br.com.financial.notification;

public interface WhatsAppClient {

  boolean isConfigured();

  WhatsAppSendResult sendTextMessage(String recipientPhone, String messageText);

  WhatsAppMediaUploadResult uploadMedia(String filename, String contentType, byte[] content);

  WhatsAppSendResult sendMediaMessage(
      String recipientPhone, String mediaId, String contentType, String filename, String caption);

  record WhatsAppSendResult(String messageId, String rawResponse) {}

  record WhatsAppMediaUploadResult(String mediaId, String rawResponse) {}

  class WhatsAppDeliveryException extends RuntimeException {
    public WhatsAppDeliveryException(String message) {
      super(message);
    }

    public WhatsAppDeliveryException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  class WhatsAppNotConfiguredException extends WhatsAppDeliveryException {
    public WhatsAppNotConfiguredException(String message) {
      super(message);
    }
  }
}
