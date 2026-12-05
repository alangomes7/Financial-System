package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import java.time.Instant;

public record WhatsAppIntegrationResponse(
    String status,
    boolean connected,
    String businessAccountId,
    String businessAccountName,
    String businessAccountStatus,
    String phoneNumberId,
    String displayPhoneNumber,
    String verifiedName,
    boolean webhookSubscribed,
    Instant connectedAt,
    Instant lastVerifiedAt,
    Instant updatedAt,
    Instant disconnectedAt,
    String lastError,
    boolean serverConfigured,
    boolean platformConfigured,
    boolean embeddedSignupEnabled,
    String embeddedSignupAppId,
    String embeddedSignupConfigId,
    String graphApiVersion) {

  public static WhatsAppIntegrationResponse from(
      WhatsAppIntegrationEntity entity, WhatsAppProperties props) {
    boolean isConnected = entity.getStatus() == WhatsAppIntegrationStatus.CONNECTED;
    return new WhatsAppIntegrationResponse(
        entity.getStatus().name(),
        isConnected,
        entity.getBusinessAccountId(),
        entity.getBusinessAccountName(),
        entity.getBusinessAccountStatus(),
        entity.getPhoneNumberId(),
        entity.getDisplayPhoneNumber(),
        entity.getVerifiedName(),
        entity.isWebhookSubscribed(),
        entity.getConnectedAt(),
        entity.getLastVerifiedAt(),
        entity.getUpdatedAt(),
        entity.getDisconnectedAt(),
        entity.getLastError(),
        props.isPlatformConfigured(),
        props.isPlatformConfigured(),
        props.isEmbeddedSignupEnabled(),
        props.isEmbeddedSignupEnabled() ? props.getAppId() : null,
        props.isEmbeddedSignupEnabled() ? props.getEmbeddedSignupConfigId() : null,
        props.getGraphApiVersion());
  }

  public static WhatsAppIntegrationResponse disconnected(WhatsAppProperties props) {
    return new WhatsAppIntegrationResponse(
        WhatsAppIntegrationStatus.DISCONNECTED.name(),
        false,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        null,
        null,
        null,
        null,
        null,
        props.isPlatformConfigured(),
        props.isPlatformConfigured(),
        props.isEmbeddedSignupEnabled(),
        props.isEmbeddedSignupEnabled() ? props.getAppId() : null,
        props.isEmbeddedSignupEnabled() ? props.getEmbeddedSignupConfigId() : null,
        props.getGraphApiVersion());
  }
}
