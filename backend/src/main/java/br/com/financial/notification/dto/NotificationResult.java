package br.com.financial.notification.dto;

import br.com.financial.notification.entity.NotificationStatus;

public record NotificationResult(
    boolean success,
    NotificationStatus status,
    String providerName,
    String externalMessageId,
    String providerResponse,
    String errorMessage,
    boolean retryable) {

  public static NotificationResult sent(
      String providerName, String externalMessageId, String providerResponse) {
    return new NotificationResult(
        true,
        NotificationStatus.SENT,
        providerName,
        externalMessageId,
        providerResponse,
        null,
        false);
  }

  public static NotificationResult failedTemporary(
      String providerName, String errorMessage, String providerResponse) {
    return new NotificationResult(
        false,
        NotificationStatus.FAILED,
        providerName,
        null,
        providerResponse,
        errorMessage,
        true);
  }

  public static NotificationResult failedPermanent(
      String providerName, String errorMessage, String providerResponse) {
    return new NotificationResult(
        false,
        NotificationStatus.FAILED,
        providerName,
        null,
        providerResponse,
        errorMessage,
        false);
  }
}
