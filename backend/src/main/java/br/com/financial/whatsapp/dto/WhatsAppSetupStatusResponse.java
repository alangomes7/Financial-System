package br.com.financial.whatsapp.dto;

import java.time.Instant;

public record WhatsAppSetupStatusResponse(
    boolean platformConfigured,
    boolean embeddedSignupEnabled,
    boolean companyConnected,
    String connectionStatus,
    String embeddedSignupAppId,
    String embeddedSignupConfigId,
    String graphApiVersion,
    String displayPhoneNumber,
    String verifiedName,
    String businessAccountId,
    String businessAccountName,
    String businessAccountStatus,
    boolean webhookSubscribed,
    Instant connectedAt,
    Instant lastVerifiedAt,
    MessagingCapabilities capabilities) {

  public record MessagingCapabilities(
      boolean textMessages,
      boolean pdfDocuments,
      boolean images,
      boolean approvedTemplates,
      int approvedTemplateCount) {}
}
