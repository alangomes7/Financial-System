package br.com.financial.whatsapp.service;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.whatsapp.client.WhatsAppCloudClient;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.BusinessAccountProfile;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.PhoneNumberProfile;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.TokenExchangeResult;
import br.com.financial.whatsapp.client.WhatsAppCloudException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.dto.AdminWhatsAppPlatformStatusResponse;
import br.com.financial.whatsapp.dto.AdminWhatsAppPlatformStatusResponse.ConfigurationRequirement;
import br.com.financial.whatsapp.dto.EmbeddedSignupRequest;
import br.com.financial.whatsapp.dto.WhatsAppIntegrationResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupStatusResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupStatusResponse.MessagingCapabilities;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.repository.WhatsAppTemplateRepository;
import br.com.financial.whatsapp.security.WhatsAppTokenCipher;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WhatsAppIntegrationService {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppIntegrationService.class);

  static final String COMPANY_UNAVAILABLE_MESSAGE =
      "Não foi possível iniciar a conexão com o WhatsApp. A integração está temporariamente indisponível. Entre em contato com o administrador da plataforma.";

  private final WhatsAppIntegrationRepository integrationRepository;
  private final WhatsAppTemplateRepository templateRepository;
  private final WhatsAppCloudClient cloudClient;
  private final WhatsAppTokenCipher tokenCipher;
  private final WhatsAppProperties properties;
  private final AuditService auditService;

  @Autowired
  public WhatsAppIntegrationService(
      WhatsAppIntegrationRepository integrationRepository,
      WhatsAppTemplateRepository templateRepository,
      WhatsAppCloudClient cloudClient,
      WhatsAppTokenCipher tokenCipher,
      WhatsAppProperties properties,
      AuditService auditService) {
    this.integrationRepository = integrationRepository;
    this.templateRepository = templateRepository;
    this.cloudClient = cloudClient;
    this.tokenCipher = tokenCipher;
    this.properties = properties;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public WhatsAppIntegrationResponse getIntegration(UUID companyId) {
    return integrationRepository
        .findByCompanyId(companyId)
        .map(entity -> WhatsAppIntegrationResponse.from(entity, properties))
        .orElseGet(() -> WhatsAppIntegrationResponse.disconnected(properties));
  }

  @Transactional(readOnly = true)
  public WhatsAppSetupStatusResponse getSetupStatus(UUID companyId) {
    WhatsAppIntegrationEntity entity =
        integrationRepository.findByCompanyId(companyId).orElse(null);
    boolean companyConnected =
        entity != null && entity.getStatus() == WhatsAppIntegrationStatus.CONNECTED;
    String connectionStatus = entity == null ? "NOT_CONNECTED" : entity.getStatus().name();
    int approvedTemplateCount =
        templateRepository
            .findByCompanyIdAndStatusOrderByTemplateNameAscLanguageCodeAsc(
                companyId, WhatsAppTemplateStatus.APPROVED)
            .size();
    boolean embeddedSignupEnabled = properties.isEmbeddedSignupEnabled();

    return new WhatsAppSetupStatusResponse(
        properties.isPlatformConfigured(),
        embeddedSignupEnabled,
        companyConnected,
        connectionStatus,
        embeddedSignupEnabled ? properties.getAppId() : null,
        embeddedSignupEnabled ? properties.getEmbeddedSignupConfigId() : null,
        properties.getGraphApiVersion(),
        entity != null ? entity.getDisplayPhoneNumber() : null,
        entity != null ? entity.getVerifiedName() : null,
        entity != null ? entity.getBusinessAccountId() : null,
        entity != null ? entity.getBusinessAccountName() : null,
        entity != null ? entity.getBusinessAccountStatus() : null,
        entity != null && entity.isWebhookSubscribed(),
        entity != null ? entity.getConnectedAt() : null,
        entity != null ? entity.getLastVerifiedAt() : null,
        new MessagingCapabilities(
            companyConnected,
            companyConnected,
            companyConnected,
            companyConnected && approvedTemplateCount > 0,
            approvedTemplateCount));
  }

  @Transactional
  public WhatsAppIntegrationResponse connectEmbeddedSignup(
      UUID companyId, UUID actorId, EmbeddedSignupRequest request) {
    if (!properties.isPlatformConfigured()) {
      log.warn(
          "Company {} attempted WhatsApp Embedded Signup while platform Meta configuration is incomplete (appIdConfigured={}, appSecretConfigured={}, tokenEncryptionStatus={}).",
          companyId,
          properties.isAppIdConfigured(),
          properties.isAppSecretConfigured(),
          properties.getTokenEncryptionKeyStatus());
      throw new BusinessRuleException(COMPANY_UNAVAILABLE_MESSAGE);
    }

    String wabaId = request.businessAccountId().trim();
    String phoneNumberId = request.phoneNumberId().trim();

    if (integrationRepository.existsByPhoneNumberIdAndStatusAndCompanyIdNot(
        phoneNumberId, WhatsAppIntegrationStatus.CONNECTED, companyId)) {
      throw new BusinessRuleException("Este número de WhatsApp já está conectado a outra empresa.");
    }

    TokenExchangeResult tokenResult;
    BusinessAccountProfile wabaProfile;
    PhoneNumberProfile profile;
    try {
      tokenResult =
          cloudClient.exchangeAuthorizationCode(request.code().trim(), request.redirectUri());
      wabaProfile = cloudClient.fetchBusinessAccountInfo(wabaId, tokenResult.accessToken());
      profile = cloudClient.fetchPhoneNumberInfo(phoneNumberId, tokenResult.accessToken());
      cloudClient.subscribeAppToWaba(wabaId, tokenResult.accessToken());
    } catch (WhatsAppCloudException ex) {
      log.warn(
          "WhatsApp embedded signup failed for company {} (HTTP {}): {}",
          companyId,
          ex.getHttpStatus(),
          ex.getMessage());
      throw new BusinessRuleException(sanitizeOnboardingFailure(ex));
    }

    String displayPhone =
        request.displayPhoneNumber() != null && !request.displayPhoneNumber().isBlank()
            ? request.displayPhoneNumber().trim()
            : profile.displayPhoneNumber();

    Instant now = Instant.now();
    WhatsAppIntegrationEntity entity =
        integrationRepository.findByCompanyId(companyId).orElseGet(WhatsAppIntegrationEntity::new);
    entity.setCompanyId(companyId);
    entity.setBusinessAccountId(wabaId);
    entity.setBusinessAccountName(wabaProfile != null ? wabaProfile.name() : null);
    entity.setBusinessAccountStatus(wabaProfile != null ? wabaProfile.accountReviewStatus() : null);
    entity.setPhoneNumberId(phoneNumberId);
    entity.setDisplayPhoneNumber(displayPhone);
    entity.setVerifiedName(profile != null ? profile.verifiedName() : null);
    entity.setAccessTokenCiphertext(tokenCipher.encrypt(tokenResult.accessToken()));
    entity.setTokenExpiresAt(tokenResult.expiresAt());
    entity.setWebhookSubscribed(true);
    entity.setStatus(WhatsAppIntegrationStatus.CONNECTED);
    entity.setLastError(null);
    entity.setConnectedAt(now);
    entity.setLastVerifiedAt(now);
    entity.setDisconnectedAt(null);
    entity.setConnectedBy(actorId);

    WhatsAppIntegrationEntity saved = integrationRepository.save(entity);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.WHATSAPP_CONNECTED,
        "WHATSAPP_INTEGRATION",
        saved.getId());
    return WhatsAppIntegrationResponse.from(saved, properties);
  }

  @Transactional(noRollbackFor = BusinessRuleException.class)
  public WhatsAppIntegrationResponse verifyConnection(UUID companyId, UUID actorId) {
    if (!properties.isPlatformConfigured()) {
      log.warn(
          "Company {} attempted WhatsApp connection verification while platform configuration is incomplete.",
          companyId);
      throw new BusinessRuleException(COMPANY_UNAVAILABLE_MESSAGE);
    }

    WhatsAppIntegrationEntity entity = requireConnectedIntegration(companyId);
    String accessToken = tokenCipher.decrypt(entity.getAccessTokenCiphertext());

    try {
      BusinessAccountProfile wabaProfile =
          cloudClient.fetchBusinessAccountInfo(entity.getBusinessAccountId(), accessToken);
      PhoneNumberProfile phoneProfile =
          cloudClient.fetchPhoneNumberInfo(entity.getPhoneNumberId(), accessToken);
      boolean subscribed =
          cloudClient.isAppSubscribedToWaba(entity.getBusinessAccountId(), accessToken);
      if (!subscribed) {
        cloudClient.subscribeAppToWaba(entity.getBusinessAccountId(), accessToken);
        subscribed = true;
      }

      if (wabaProfile != null) {
        if (wabaProfile.name() != null && !wabaProfile.name().isBlank()) {
          entity.setBusinessAccountName(wabaProfile.name());
        }
        if (wabaProfile.accountReviewStatus() != null
            && !wabaProfile.accountReviewStatus().isBlank()) {
          entity.setBusinessAccountStatus(wabaProfile.accountReviewStatus());
        }
      }
      if (phoneProfile != null) {
        if (phoneProfile.displayPhoneNumber() != null
            && !phoneProfile.displayPhoneNumber().isBlank()) {
          entity.setDisplayPhoneNumber(phoneProfile.displayPhoneNumber());
        }
        if (phoneProfile.verifiedName() != null && !phoneProfile.verifiedName().isBlank()) {
          entity.setVerifiedName(phoneProfile.verifiedName());
        }
      }
      entity.setWebhookSubscribed(subscribed);
      entity.setLastVerifiedAt(Instant.now());
      entity.setLastError(null);
      WhatsAppIntegrationEntity saved = integrationRepository.save(entity);
      return WhatsAppIntegrationResponse.from(saved, properties);
    } catch (WhatsAppCloudException ex) {
      log.warn(
          "WhatsApp connection verification failed for company {} (HTTP {}): {}",
          companyId,
          ex.getHttpStatus(),
          ex.getMessage());
      if (ex.getHttpStatus() == 401 || ex.getHttpStatus() == 403) {
        entity.setLastError(
            "As credenciais de acesso do WhatsApp expiraram ou foram revogadas. Reconecte sua conta.");
        integrationRepository.save(entity);
        throw new BusinessRuleException(
            "As credenciais de acesso do WhatsApp expiraram ou foram revogadas. Reconecte sua conta para continuar enviando mensagens.");
      }
      throw new BusinessRuleException(
          "Não foi possível validar a conexão com o WhatsApp no momento. Tente novamente em instantes.");
    }
  }

  @Transactional
  public void disconnect(UUID companyId, UUID actorId) {
    WhatsAppIntegrationEntity entity =
        integrationRepository
            .findByCompanyId(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("WhatsApp integration not found"));
    entity.setStatus(WhatsAppIntegrationStatus.DISCONNECTED);
    entity.setDisconnectedAt(Instant.now());
    entity.setWebhookSubscribed(false);
    entity.setLastError(null);
    String revokedMarker = "revoked:" + UUID.randomUUID();
    entity.setAccessTokenCiphertext(
        properties.isTokenEncryptionKeyValid()
            ? tokenCipher.encrypt(revokedMarker)
            : revokedMarker);
    integrationRepository.save(entity);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.WHATSAPP_DISCONNECTED,
        "WHATSAPP_INTEGRATION",
        entity.getId());
  }

  @Transactional(readOnly = true)
  public WhatsAppIntegrationEntity requireConnectedIntegration(UUID companyId) {
    return integrationRepository
        .findByCompanyId(companyId)
        .filter(i -> i.getStatus() == WhatsAppIntegrationStatus.CONNECTED)
        .orElseThrow(
            () ->
                new BusinessRuleException(
                    "Conecte um número do WhatsApp Business antes de enviar mensagens."));
  }

  @Transactional(readOnly = true)
  public AdminWhatsAppPlatformStatusResponse getPlatformProviderStatus() {
    boolean appIdConfigured = properties.isAppIdConfigured();
    boolean appSecretConfigured = properties.isAppSecretConfigured();
    boolean embeddedConfigConfigured = properties.isEmbeddedSignupConfigIdConfigured();
    boolean webhookVerifyConfigured = properties.isWebhookVerifyTokenConfigured();
    String encryptionStatus = properties.getTokenEncryptionKeyStatus();
    boolean encryptionConfigured = "CONFIGURED".equals(encryptionStatus);
    boolean platformConfigured = properties.isPlatformConfigured();
    boolean embeddedSignupEnabled = properties.isEmbeddedSignupEnabled();
    boolean webhookConfigured = properties.isWebhookConfigured();
    boolean platformReady = embeddedSignupEnabled && webhookConfigured;
    long connectedCount = integrationRepository.countByStatus(WhatsAppIntegrationStatus.CONNECTED);

    List<ConfigurationRequirement> requirements =
        List.of(
            new ConfigurationRequirement(
                "meta_app_id",
                "Meta App ID",
                appIdConfigured,
                appIdConfigured ? "CONFIGURED" : "MISSING",
                "APP_WHATSAPP_META_APP_ID",
                "Identificador público do aplicativo Meta registrado para WhatsApp Cloud API."),
            new ConfigurationRequirement(
                "meta_app_secret",
                "Meta App Secret",
                appSecretConfigured,
                appSecretConfigured ? "CONFIGURED" : "MISSING",
                "APP_WHATSAPP_META_APP_SECRET",
                "Segredo OAuth do aplicativo Meta utilizado para trocar códigos e validar assinaturas de webhook."),
            new ConfigurationRequirement(
                "embedded_signup_config_id",
                "Embedded Signup Config ID",
                embeddedConfigConfigured,
                embeddedConfigConfigured ? "CONFIGURED" : "MISSING",
                "APP_WHATSAPP_EMBEDDED_SIGNUP_CONFIG_ID",
                "Identificador da configuração do Meta Embedded Signup para onboarding assistido das empresas."),
            new ConfigurationRequirement(
                "token_encryption_key",
                "Chave de criptografia de tokens (AES-256-GCM)",
                encryptionConfigured,
                encryptionStatus,
                "APP_WHATSAPP_TOKEN_ENCRYPTION_KEY",
                "Chave Base64 de 32 bytes usada para criptografar os tokens de acesso por empresa no banco de dados."),
            new ConfigurationRequirement(
                "webhook_verify_token",
                "Token de verificação de webhook",
                webhookVerifyConfigured,
                webhookVerifyConfigured ? "CONFIGURED" : "MISSING",
                "APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN",
                "Token usado pelo endpoint de webhook da plataforma para responder ao desafio de assinatura da Meta."));

    return new AdminWhatsAppPlatformStatusResponse(
        platformReady,
        platformConfigured,
        appIdConfigured,
        appSecretConfigured,
        embeddedSignupEnabled,
        embeddedConfigConfigured,
        webhookConfigured,
        webhookVerifyConfigured,
        encryptionConfigured,
        encryptionStatus,
        properties.getGraphApiVersion(),
        "/api/v1/whatsapp/webhook",
        connectedCount,
        requirements);
  }

  private static String sanitizeOnboardingFailure(WhatsAppCloudException ex) {
    int status = ex.getHttpStatus();
    if (status == 400 || status == 401 || status == 403) {
      return "Não foi possível validar a autorização com a Meta. Verifique se a conta comercial e o número foram selecionados corretamente e tente conectar novamente.";
    }
    if (status == 429 || status >= 500) {
      return "Os serviços da Meta estão temporariamente indisponíveis. Aguarde alguns instantes e tente conectar novamente.";
    }
    return "Não foi possível concluir a validação da sua conta WhatsApp Business. Tente novamente.";
  }
}
