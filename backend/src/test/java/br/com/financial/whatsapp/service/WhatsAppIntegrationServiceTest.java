package br.com.financial.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.whatsapp.client.WhatsAppCloudClient;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.BusinessAccountProfile;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.PhoneNumberProfile;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.TokenExchangeResult;
import br.com.financial.whatsapp.client.WhatsAppCloudException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.dto.EmbeddedSignupRequest;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.entity.WhatsAppTemplateEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.repository.WhatsAppTemplateRepository;
import br.com.financial.whatsapp.security.WhatsAppTokenCipher;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WhatsAppIntegrationServiceTest {

  private WhatsAppIntegrationRepository integrationRepository;
  private WhatsAppTemplateRepository templateRepository;
  private WhatsAppCloudClient cloudClient;
  private WhatsAppTokenCipher tokenCipher;
  private WhatsAppProperties properties;
  private AuditService auditService;
  private WhatsAppIntegrationService service;

  @BeforeEach
  void setUp() {
    integrationRepository = mock(WhatsAppIntegrationRepository.class);
    templateRepository = mock(WhatsAppTemplateRepository.class);
    cloudClient = mock(WhatsAppCloudClient.class);
    properties = new WhatsAppProperties();
    properties.setAppId("meta-app-id");
    properties.setAppSecret("meta-app-secret");
    properties.setEmbeddedSignupConfigId("meta-config-id");
    properties.setWebhookVerifyToken("verify-token-123");
    byte[] raw = new byte[32];
    new SecureRandom().nextBytes(raw);
    properties.setTokenEncryptionKey(Base64.getEncoder().encodeToString(raw));
    tokenCipher = new WhatsAppTokenCipher(properties);
    auditService = mock(AuditService.class);
    when(templateRepository.findByCompanyIdAndStatusOrderByTemplateNameAscLanguageCodeAsc(
            any(), eq(WhatsAppTemplateStatus.APPROVED)))
        .thenReturn(List.of());
    service =
        new WhatsAppIntegrationService(
            integrationRepository,
            templateRepository,
            cloudClient,
            tokenCipher,
            properties,
            auditService);
  }

  @Test
  void embeddedSignupValidatesWabaPhoneWebhookAndEncryptsToken() {
    UUID companyId = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();

    when(integrationRepository.existsByPhoneNumberIdAndStatusAndCompanyIdNot(
            "pn-123", WhatsAppIntegrationStatus.CONNECTED, companyId))
        .thenReturn(false);
    when(cloudClient.exchangeAuthorizationCode("oauth-code", null))
        .thenReturn(new TokenExchangeResult("EAAG_SECRET_TOKEN", Instant.now().plusSeconds(3600)));
    when(cloudClient.fetchBusinessAccountInfo("waba-1", "EAAG_SECRET_TOKEN"))
        .thenReturn(new BusinessAccountProfile("waba-1", "Empresa Alpha WABA", "APPROVED"));
    when(cloudClient.fetchPhoneNumberInfo("pn-123", "EAAG_SECRET_TOKEN"))
        .thenReturn(new PhoneNumberProfile("+55 11 99999-0000", "Empresa Alpha"));
    when(integrationRepository.findByCompanyId(companyId)).thenReturn(Optional.empty());
    when(integrationRepository.save(any()))
        .thenAnswer(
            inv -> {
              WhatsAppIntegrationEntity e = inv.getArgument(0);
              e.setId(UUID.randomUUID());
              return e;
            });

    var response =
        service.connectEmbeddedSignup(
            companyId,
            actorId,
            new EmbeddedSignupRequest("oauth-code", "waba-1", "pn-123", null, null));

    assertThat(response.connected()).isTrue();
    assertThat(response.displayPhoneNumber()).isEqualTo("+55 11 99999-0000");
    assertThat(response.verifiedName()).isEqualTo("Empresa Alpha");
    assertThat(response.businessAccountName()).isEqualTo("Empresa Alpha WABA");
    assertThat(response.businessAccountStatus()).isEqualTo("APPROVED");
    assertThat(response.webhookSubscribed()).isTrue();
    assertThat(response.lastVerifiedAt()).isNotNull();

    verify(cloudClient).subscribeAppToWaba("waba-1", "EAAG_SECRET_TOKEN");

    ArgumentCaptor<WhatsAppIntegrationEntity> captor =
        ArgumentCaptor.forClass(WhatsAppIntegrationEntity.class);
    verify(integrationRepository).save(captor.capture());
    assertThat(captor.getValue().getAccessTokenCiphertext()).doesNotContain("EAAG_SECRET_TOKEN");
    assertThat(tokenCipher.decrypt(captor.getValue().getAccessTokenCiphertext()))
        .isEqualTo("EAAG_SECRET_TOKEN");
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            any(),
            eq(AuditAction.WHATSAPP_CONNECTED),
            eq("WHATSAPP_INTEGRATION"),
            any());
  }

  @Test
  void rejectsPhoneNumberAlreadyConnectedToAnotherCompany() {
    UUID companyId = UUID.randomUUID();
    when(integrationRepository.existsByPhoneNumberIdAndStatusAndCompanyIdNot(
            "pn-123", WhatsAppIntegrationStatus.CONNECTED, companyId))
        .thenReturn(true);

    assertThatThrownBy(
            () ->
                service.connectEmbeddedSignup(
                    companyId,
                    UUID.randomUUID(),
                    new EmbeddedSignupRequest("code", "waba", "pn-123", null, null)))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("outra empresa");
  }

  @Test
  void missingPlatformConfigHidesEnvVarsFromCompanyUsers() {
    properties.setAppSecret("");
    UUID companyId = UUID.randomUUID();

    var setup = service.getSetupStatus(companyId);
    assertThat(setup.platformConfigured()).isFalse();
    assertThat(setup.embeddedSignupEnabled()).isFalse();
    assertThat(setup.companyConnected()).isFalse();
    assertThat(setup.connectionStatus()).isEqualTo("NOT_CONNECTED");
    assertThat(setup.embeddedSignupAppId()).isNull();
    assertThat(setup.embeddedSignupConfigId()).isNull();

    assertThatThrownBy(
            () ->
                service.connectEmbeddedSignup(
                    companyId,
                    UUID.randomUUID(),
                    new EmbeddedSignupRequest("code", "waba", "pn-123", null, null)))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("temporariamente indisponível")
        .hasMessageNotContaining("APP_WHATSAPP_")
        .hasMessageNotContaining("Configuração Meta pendente");
  }

  @Test
  void returnsSetupStatusWithCapabilitiesForConnectedCompany() {
    UUID companyId = UUID.randomUUID();
    WhatsAppIntegrationEntity entity = new WhatsAppIntegrationEntity();
    entity.setId(UUID.randomUUID());
    entity.setCompanyId(companyId);
    entity.setBusinessAccountId("waba-1");
    entity.setBusinessAccountName("Alpha WABA");
    entity.setBusinessAccountStatus("APPROVED");
    entity.setPhoneNumberId("pn-1");
    entity.setDisplayPhoneNumber("+55 11 99999-0000");
    entity.setVerifiedName("Alpha");
    entity.setWebhookSubscribed(true);
    entity.setStatus(WhatsAppIntegrationStatus.CONNECTED);
    entity.setConnectedAt(Instant.now());
    entity.setLastVerifiedAt(Instant.now());

    WhatsAppTemplateEntity approvedTemplate = new WhatsAppTemplateEntity();
    approvedTemplate.setTemplateName("lembrete");
    approvedTemplate.setStatus(WhatsAppTemplateStatus.APPROVED);

    when(integrationRepository.findByCompanyId(companyId)).thenReturn(Optional.of(entity));
    when(templateRepository.findByCompanyIdAndStatusOrderByTemplateNameAscLanguageCodeAsc(
            companyId, WhatsAppTemplateStatus.APPROVED))
        .thenReturn(List.of(approvedTemplate));

    var status = service.getSetupStatus(companyId);
    assertThat(status.platformConfigured()).isTrue();
    assertThat(status.embeddedSignupEnabled()).isTrue();
    assertThat(status.companyConnected()).isTrue();
    assertThat(status.connectionStatus()).isEqualTo("CONNECTED");
    assertThat(status.capabilities().textMessages()).isTrue();
    assertThat(status.capabilities().pdfDocuments()).isTrue();
    assertThat(status.capabilities().images()).isTrue();
    assertThat(status.capabilities().approvedTemplates()).isTrue();
    assertThat(status.capabilities().approvedTemplateCount()).isEqualTo(1);
  }

  @Test
  void verifyConnectionUpdatesMetadataAndRecordsSafeAuthFailure() {
    UUID companyId = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();
    WhatsAppIntegrationEntity entity = new WhatsAppIntegrationEntity();
    entity.setId(UUID.randomUUID());
    entity.setCompanyId(companyId);
    entity.setBusinessAccountId("waba-1");
    entity.setPhoneNumberId("pn-1");
    entity.setAccessTokenCiphertext(tokenCipher.encrypt("valid-token"));
    entity.setStatus(WhatsAppIntegrationStatus.CONNECTED);

    when(integrationRepository.findByCompanyId(companyId)).thenReturn(Optional.of(entity));
    when(integrationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(cloudClient.fetchBusinessAccountInfo("waba-1", "valid-token"))
        .thenReturn(new BusinessAccountProfile("waba-1", "Alpha Atualizada", "APPROVED"));
    when(cloudClient.fetchPhoneNumberInfo("pn-1", "valid-token"))
        .thenReturn(new PhoneNumberProfile("+55 11 98888-7777", "Alpha Verified"));
    when(cloudClient.isAppSubscribedToWaba("waba-1", "valid-token")).thenReturn(false);

    var verified = service.verifyConnection(companyId, actorId);
    assertThat(verified.businessAccountName()).isEqualTo("Alpha Atualizada");
    assertThat(verified.displayPhoneNumber()).isEqualTo("+55 11 98888-7777");
    assertThat(verified.webhookSubscribed()).isTrue();
    assertThat(verified.lastVerifiedAt()).isNotNull();
    verify(cloudClient).subscribeAppToWaba("waba-1", "valid-token");

    when(cloudClient.fetchBusinessAccountInfo("waba-1", "valid-token"))
        .thenThrow(new WhatsAppCloudException("Invalid OAuth access token", false, false, 401));
    assertThatThrownBy(() -> service.verifyConnection(companyId, actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("expiraram ou foram revogadas");
    assertThat(entity.getLastError()).contains("expiraram ou foram revogadas");
  }

  @Test
  void platformProviderStatusExposesMaskedIndicatorsOnly() {
    when(integrationRepository.countByStatus(WhatsAppIntegrationStatus.CONNECTED)).thenReturn(3L);

    var ready = service.getPlatformProviderStatus();
    assertThat(ready.platformReady()).isTrue();
    assertThat(ready.platformConfigured()).isTrue();
    assertThat(ready.embeddedSignupEnabled()).isTrue();
    assertThat(ready.webhookConfigured()).isTrue();
    assertThat(ready.tokenEncryptionConfigured()).isTrue();
    assertThat(ready.tokenEncryptionStatus()).isEqualTo("CONFIGURED");
    assertThat(ready.connectedCompaniesCount()).isEqualTo(3L);
    assertThat(ready.requirements()).hasSize(5);

    properties.setTokenEncryptionKey("not-valid-base64-key");
    properties.setAppSecret("");
    var incomplete = service.getPlatformProviderStatus();
    assertThat(incomplete.platformReady()).isFalse();
    assertThat(incomplete.metaAppSecretConfigured()).isFalse();
    assertThat(incomplete.tokenEncryptionConfigured()).isFalse();
    assertThat(incomplete.tokenEncryptionStatus()).isEqualTo("INVALID_FORMAT");
  }
}
