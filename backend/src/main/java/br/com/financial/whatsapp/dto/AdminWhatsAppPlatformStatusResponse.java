package br.com.financial.whatsapp.dto;

import java.util.List;

public record AdminWhatsAppPlatformStatusResponse(
    boolean platformReady,
    boolean platformConfigured,
    boolean metaAppIdConfigured,
    boolean metaAppSecretConfigured,
    boolean embeddedSignupEnabled,
    boolean embeddedSignupConfigIdConfigured,
    boolean webhookConfigured,
    boolean webhookVerifyTokenConfigured,
    boolean tokenEncryptionConfigured,
    String tokenEncryptionStatus,
    String graphApiVersion,
    String webhookCallbackPath,
    long connectedCompaniesCount,
    List<ConfigurationRequirement> requirements) {

  public record ConfigurationRequirement(
      String key,
      String label,
      boolean configured,
      String status,
      String envVarName,
      String description) {}
}
