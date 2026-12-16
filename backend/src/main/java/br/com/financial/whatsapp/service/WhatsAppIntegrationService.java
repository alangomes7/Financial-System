package br.com.financial.whatsapp.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.dto.ConnectWhatsAppRequest;
import br.com.financial.whatsapp.dto.RotateWhatsAppTokenRequest;
import br.com.financial.whatsapp.dto.WhatsAppIntegrationResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupInstructionsResponse;
import br.com.financial.whatsapp.entity.WhatsAppIntegration;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.security.CredentialEncryptionService;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class WhatsAppIntegrationService {

  private final WhatsAppIntegrationRepository whatsAppIntegrationRepository;
  private final CredentialEncryptionService credentialEncryptionService;
  private final WhatsAppProperties whatsAppProperties;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public WhatsAppIntegrationResponse getIntegration() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    WhatsAppIntegration integration =
        whatsAppIntegrationRepository
            .findByCompanyId(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("WhatsApp integration is not configured"));
    return toResponse(integration);
  }

  @Transactional
  public WhatsAppIntegrationResponse connectOrUpdateIntegration(ConnectWhatsAppRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    String phoneNumberId = request.phoneNumberId().trim();

    if (whatsAppIntegrationRepository.existsByPhoneNumberIdAndCompanyIdNot(
        phoneNumberId, companyId)) {
      throw new ConflictException(
          "This WhatsApp Phone Number ID is already connected to another company");
    }

    WhatsAppIntegration integration =
        whatsAppIntegrationRepository
            .findByCompanyId(companyId)
            .orElseGet(
                () -> {
                  WhatsAppIntegration created = new WhatsAppIntegration();
                  created.setCompanyId(companyId);
                  return created;
                });

    integration.setWabaId(request.wabaId().trim());
    integration.setPhoneNumberId(phoneNumberId);
    integration.setDisplayPhoneNumber(
        StringUtils.hasText(request.displayPhoneNumber())
            ? request.displayPhoneNumber().trim()
            : null);
    integration.setEncryptedAccessToken(
        credentialEncryptionService.encrypt(request.accessToken().trim()));
    integration.setTokenExpiresAt(request.tokenExpiresAt());
    integration.setStatus(WhatsAppIntegrationStatus.CONNECTED);
    integration.setVerifiedAt(Instant.now(clock));
    integration.setLastError(null);

    integration = whatsAppIntegrationRepository.save(integration);
    return toResponse(integration);
  }

  @Transactional
  public WhatsAppIntegrationResponse completeEmbeddedSignup(ConnectWhatsAppRequest request) {
    return connectOrUpdateIntegration(request);
  }

  @Transactional
  public WhatsAppIntegrationResponse rotateToken(RotateWhatsAppTokenRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    WhatsAppIntegration integration =
        whatsAppIntegrationRepository
            .findByCompanyId(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("WhatsApp integration is not configured"));

    integration.setEncryptedAccessToken(
        credentialEncryptionService.encrypt(request.accessToken().trim()));
    integration.setTokenExpiresAt(request.tokenExpiresAt());
    integration.setLastError(null);
    if (integration.getStatus() == WhatsAppIntegrationStatus.ERROR) {
      integration.setStatus(WhatsAppIntegrationStatus.CONNECTED);
    }

    integration = whatsAppIntegrationRepository.save(integration);
    return toResponse(integration);
  }

  @Transactional
  public WhatsAppIntegrationResponse disconnect() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    WhatsAppIntegration integration =
        whatsAppIntegrationRepository
            .findByCompanyId(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("WhatsApp integration is not configured"));

    integration.setStatus(WhatsAppIntegrationStatus.DISCONNECTED);
    integration.setEncryptedAccessToken("");
    integration.setTokenExpiresAt(null);
    integration.setLastError(null);

    integration = whatsAppIntegrationRepository.save(integration);
    return toResponse(integration);
  }

  @Transactional(readOnly = true)
  public WhatsAppSetupInstructionsResponse getSetupInstructions() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    WhatsAppIntegration integration =
        whatsAppIntegrationRepository.findByCompanyId(companyId).orElse(null);

    boolean connected =
        integration != null && integration.getStatus() == WhatsAppIntegrationStatus.CONNECTED;
    String status =
        integration != null ? integration.getStatus().name() : "NOT_CONFIGURED";

    return new WhatsAppSetupInstructionsResponse(
        "/api/webhooks/whatsapp",
        whatsAppProperties.getApiVersion(),
        whatsAppProperties.getEmbeddedSignupAppId(),
        whatsAppProperties.getEmbeddedSignupConfigId(),
        connected,
        status,
        List.of("whatsapp_business_management", "whatsapp_business_messaging"),
        List.of(
            "Launch Meta Embedded Signup using the configured App ID and Config ID.",
            "Grant whatsapp_business_management and whatsapp_business_messaging permissions.",
            "Select or register the company WhatsApp Business Account (WABA) and Phone Number.",
            "Submit the resulting WABA ID, Phone Number ID, and access token to /api/whatsapp/integration/embedded-signup.",
            "Configure the Meta webhook callback URL to /api/webhooks/whatsapp and subscribe to the 'messages' field."));
  }

  private WhatsAppIntegrationResponse toResponse(WhatsAppIntegration integration) {
    boolean tokenConfigured = StringUtils.hasText(integration.getEncryptedAccessToken());
    String tokenStatus = resolveTokenStatus(tokenConfigured, integration.getTokenExpiresAt());
    return new WhatsAppIntegrationResponse(
        integration.getId(),
        integration.getWabaId(),
        integration.getPhoneNumberId(),
        integration.getDisplayPhoneNumber(),
        integration.getStatus(),
        tokenConfigured,
        integration.getTokenExpiresAt(),
        tokenStatus,
        integration.getVerifiedAt(),
        integration.getLastError(),
        integration.getCreatedAt(),
        integration.getUpdatedAt());
  }

  private String resolveTokenStatus(boolean tokenConfigured, Instant tokenExpiresAt) {
    if (!tokenConfigured) {
      return "MISSING";
    }
    if (tokenExpiresAt == null) {
      return "VALID";
    }
    Instant now = Instant.now(clock);
    if (tokenExpiresAt.isBefore(now)) {
      return "EXPIRED";
    }
    Instant warningThreshold =
        now.plus(whatsAppProperties.getTokenExpiryWarningDays(), ChronoUnit.DAYS);
    if (tokenExpiresAt.isBefore(warningThreshold)) {
      return "EXPIRING_SOON";
    }
    return "VALID";
  }
}
