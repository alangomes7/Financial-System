package br.com.financial.whatsapp.dto;

import java.util.List;

public record WhatsAppSetupInstructionsResponse(
    String webhookCallbackPath,
    String apiVersion,
    String embeddedSignupAppId,
    String embeddedSignupConfigId,
    boolean connected,
    String connectionStatus,
    List<String> requiredPermissions,
    List<String> steps) {}
