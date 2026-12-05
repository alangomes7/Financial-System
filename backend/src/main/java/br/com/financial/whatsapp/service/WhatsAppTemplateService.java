package br.com.financial.whatsapp.service;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.whatsapp.client.WhatsAppCloudClient;
import br.com.financial.whatsapp.client.WhatsAppCloudClient.MetaTemplateSummary;
import br.com.financial.whatsapp.client.WhatsAppCloudException;
import br.com.financial.whatsapp.dto.WhatsAppTemplateRequest;
import br.com.financial.whatsapp.dto.WhatsAppTemplateResponse;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import br.com.financial.whatsapp.repository.WhatsAppTemplateRepository;
import br.com.financial.whatsapp.security.WhatsAppTokenCipher;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WhatsAppTemplateService {

  private final WhatsAppTemplateRepository templateRepository;
  private final WhatsAppIntegrationService integrationService;
  private final WhatsAppCloudClient cloudClient;
  private final WhatsAppTokenCipher tokenCipher;
  private final AuditService auditService;

  public WhatsAppTemplateService(
      WhatsAppTemplateRepository templateRepository,
      WhatsAppIntegrationService integrationService,
      WhatsAppCloudClient cloudClient,
      WhatsAppTokenCipher tokenCipher,
      AuditService auditService) {
    this.templateRepository = templateRepository;
    this.integrationService = integrationService;
    this.cloudClient = cloudClient;
    this.tokenCipher = tokenCipher;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public List<WhatsAppTemplateResponse> listTemplates(
      UUID companyId, WhatsAppTemplateStatus status) {
    List<WhatsAppTemplateEntity> entities =
        status == null
            ? templateRepository.findByCompanyIdOrderByTemplateNameAscLanguageCodeAsc(companyId)
            : templateRepository.findByCompanyIdAndStatusOrderByTemplateNameAscLanguageCodeAsc(
                companyId, status);
    return entities.stream().map(WhatsAppTemplateResponse::from).toList();
  }

  @Transactional
  public WhatsAppTemplateResponse upsertTemplate(UUID companyId, WhatsAppTemplateRequest request) {
    String name = request.templateName().trim();
    String language = request.languageCode().trim();
    WhatsAppTemplateEntity entity =
        templateRepository
            .findByCompanyIdAndTemplateNameAndLanguageCode(companyId, name, language)
            .orElseGet(WhatsAppTemplateEntity::new);
    entity.setCompanyId(companyId);
    entity.setTemplateName(name);
    entity.setLanguageCode(language);
    entity.setCategory(request.category().trim().toUpperCase(Locale.ROOT));
    entity.setStatus(request.status() != null ? request.status() : WhatsAppTemplateStatus.PENDING);
    entity.setBodyPreview(request.bodyPreview());
    entity.setParameterCount(request.parameterCount() != null ? request.parameterCount() : 0);
    return WhatsAppTemplateResponse.from(templateRepository.save(entity));
  }

  @Transactional
  public List<WhatsAppTemplateResponse> syncFromMeta(UUID companyId, UUID actorId) {
    WhatsAppIntegrationEntity integration =
        integrationService.requireConnectedIntegration(companyId);
    String accessToken = tokenCipher.decrypt(integration.getAccessTokenCiphertext());

    List<MetaTemplateSummary> remoteTemplates;
    try {
      remoteTemplates = cloudClient.fetchTemplates(integration.getBusinessAccountId(), accessToken);
    } catch (WhatsAppCloudException ex) {
      throw new BusinessRuleException("Failed to sync templates from Meta: " + ex.getMessage());
    }

    Instant now = Instant.now();
    for (MetaTemplateSummary remote : remoteTemplates) {
      WhatsAppTemplateEntity entity =
          templateRepository
              .findByCompanyIdAndTemplateNameAndLanguageCode(
                  companyId, remote.templateName(), remote.languageCode())
              .orElseGet(WhatsAppTemplateEntity::new);
      entity.setCompanyId(companyId);
      entity.setProviderTemplateId(remote.providerTemplateId());
      entity.setTemplateName(remote.templateName());
      entity.setLanguageCode(remote.languageCode());
      entity.setStatus(remote.status());
      entity.setCategory(remote.category());
      entity.setBodyPreview(remote.bodyPreview());
      entity.setParameterCount(remote.parameterCount());
      entity.setLastSyncedAt(now);
      templateRepository.save(entity);
    }

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.WHATSAPP_TEMPLATE_SYNCED,
        "WHATSAPP_TEMPLATE",
        integration.getId());

    return listTemplates(companyId, null);
  }

  @Transactional
  public void deleteTemplate(UUID companyId, UUID templateId) {
    WhatsAppTemplateEntity entity =
        templateRepository
            .findByIdAndCompanyId(templateId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("WhatsApp template not found"));
    templateRepository.delete(entity);
  }
}
