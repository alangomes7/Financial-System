package br.com.financial.whatsapp.service;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.whatsapp.dto.WhatsAppMessageResponse;
import br.com.financial.whatsapp.dto.WhatsAppMessageStatusEventResponse;
import br.com.financial.whatsapp.dto.WhatsAppMessageStatusResponse;
import br.com.financial.whatsapp.dto.WhatsAppTestMessageRequest;
import br.com.financial.whatsapp.dto.WhatsAppTextMessageRequest;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppMediaEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessagePurpose;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatusEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageType;
import br.com.financial.whatsapp.repository.WhatsAppMediaRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageStatusRepository;
import br.com.financial.whatsapp.service.WhatsAppMediaValidator.ValidatedMedia;
import br.com.financial.whatsapp.service.WhatsAppPolicyService.ValidatedRecipient;
import br.com.financial.whatsapp.service.WhatsAppSalePort.GeneratedSaleDocument;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class WhatsAppMessageService {

  private final WhatsAppIntegrationService integrationService;
  private final WhatsAppPolicyService policyService;
  private final WhatsAppMediaValidator mediaValidator;
  private final WhatsAppMediaService mediaService;
  private final WhatsAppMessageRepository messageRepository;
  private final WhatsAppMediaRepository mediaRepository;
  private final WhatsAppMessageStatusRepository statusRepository;
  private final CustomerRepository customerRepository;
  private final WhatsAppSalePort salePort;
  private final WhatsAppOutboxProcessor outboxProcessor;
  private final AuditService auditService;

  public WhatsAppMessageService(
      WhatsAppIntegrationService integrationService,
      WhatsAppPolicyService policyService,
      WhatsAppMediaValidator mediaValidator,
      WhatsAppMediaService mediaService,
      WhatsAppMessageRepository messageRepository,
      WhatsAppMediaRepository mediaRepository,
      WhatsAppMessageStatusRepository statusRepository,
      CustomerRepository customerRepository,
      WhatsAppSalePort salePort,
      WhatsAppOutboxProcessor outboxProcessor,
      AuditService auditService) {
    this.integrationService = integrationService;
    this.policyService = policyService;
    this.mediaValidator = mediaValidator;
    this.mediaService = mediaService;
    this.messageRepository = messageRepository;
    this.mediaRepository = mediaRepository;
    this.statusRepository = statusRepository;
    this.customerRepository = customerRepository;
    this.salePort = salePort;
    this.outboxProcessor = outboxProcessor;
    this.auditService = auditService;
  }

  @Transactional
  public WhatsAppMessageResponse queueTextOrTemplateMessage(
      UUID companyId, UUID actorId, WhatsAppTextMessageRequest request) {
    WhatsAppIntegrationEntity integration =
        integrationService.requireConnectedIntegration(companyId);

    String idempotencyKey = request.idempotencyKey().trim();
    Optional<WhatsAppMessageEntity> existing =
        messageRepository.findByCompanyIdAndIdempotencyKey(companyId, idempotencyKey);
    if (existing.isPresent()) {
      return toSingleResponse(companyId, existing.get());
    }

    boolean isTemplate = request.templateName() != null && !request.templateName().isBlank();
    if (!isTemplate && (request.text() == null || request.text().isBlank())) {
      throw new InvalidRequestException(
          "Provide message text or select an approved Meta template.");
    }

    ValidatedRecipient recipient =
        policyService.validateAndResolveRecipient(
            companyId,
            request.customerId(),
            isTemplate,
            request.templateName(),
            request.templateLanguage());
    validateSaleOwnership(companyId, request.saleId(), recipient.customer().getId());

    WhatsAppMessageEntity msg = new WhatsAppMessageEntity();
    msg.setCompanyId(companyId);
    msg.setIntegrationId(integration.getId());
    msg.setCustomerId(recipient.customer().getId());
    msg.setSaleId(request.saleId());
    msg.setRecipientPhone(recipient.normalizedPhone());
    msg.setMessageType(isTemplate ? WhatsAppMessageType.TEMPLATE : WhatsAppMessageType.TEXT);
    msg.setPurpose(request.purpose() != null ? request.purpose() : WhatsAppMessagePurpose.GENERAL);
    msg.setBody(
        isTemplate
            ? "[Template: "
                + request.templateName().trim()
                + " ("
                + request.templateLanguage().trim()
                + ")]"
            : request.text().trim());
    msg.setTemplateName(isTemplate ? request.templateName().trim() : null);
    msg.setTemplateLanguage(isTemplate ? request.templateLanguage().trim() : null);
    msg.setTemplateParameters(
        isTemplate && request.templateParameters() != null
            ? List.copyOf(request.templateParameters())
            : null);
    msg.setStatus(WhatsAppMessageStatus.QUEUED);
    msg.setIdempotencyKey(idempotencyKey);
    msg.setNextAttemptAt(Instant.now());
    msg.setCreatedBy(actorId);

    return persistAndSchedule(msg, recipient.customer().getColaborador(), null, actorId);
  }

  @Transactional
  public WhatsAppMessageResponse queueTestMessage(
      UUID companyId, UUID actorId, WhatsAppTestMessageRequest request) {
    String idempotencyKey =
        request.idempotencyKey() != null && !request.idempotencyKey().isBlank()
            ? request.idempotencyKey().trim()
            : "test-" + UUID.randomUUID();
    String bodyText =
        request.text() != null && !request.text().isBlank()
            ? request.text().trim()
            : "Mensagem de teste da integração WhatsApp Cloud API.";

    WhatsAppTextMessageRequest delegated =
        new WhatsAppTextMessageRequest(
            request.customerId(),
            null,
            WhatsAppMessagePurpose.TEST,
            request.templateName() != null && !request.templateName().isBlank() ? null : bodyText,
            request.templateName(),
            request.templateLanguage(),
            request.templateParameters(),
            idempotencyKey);
    return queueTextOrTemplateMessage(companyId, actorId, delegated);
  }

  @Transactional
  public WhatsAppMessageResponse queueDocumentMessage(
      UUID companyId,
      UUID actorId,
      UUID customerId,
      UUID saleId,
      WhatsAppMessagePurpose purpose,
      String caption,
      String idempotencyKey,
      MultipartFile file,
      boolean useLatestSalePdf) {
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new InvalidRequestException("idempotencyKey is required.");
    }
    WhatsAppIntegrationEntity integration =
        integrationService.requireConnectedIntegration(companyId);

    String cleanKey = idempotencyKey.trim();
    Optional<WhatsAppMessageEntity> existing =
        messageRepository.findByCompanyIdAndIdempotencyKey(companyId, cleanKey);
    if (existing.isPresent()) {
      return toSingleResponse(companyId, existing.get());
    }

    ValidatedRecipient recipient =
        policyService.validateAndResolveRecipient(companyId, customerId, false, null, null);
    validateSaleOwnership(companyId, saleId, recipient.customer().getId());

    ValidatedMedia validatedMedia;
    if (useLatestSalePdf) {
      if (saleId == null) {
        throw new InvalidRequestException("saleId is required when useLatestSalePdf is enabled.");
      }
      GeneratedSaleDocument generated =
          salePort
              .generateLatestSalePdf(companyId, saleId, recipient.customer().getId())
              .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));
      validatedMedia =
          mediaValidator.validateGeneratedPdf(generated.filename(), generated.content());
    } else {
      validatedMedia = mediaValidator.validateDocument(file);
    }

    String cleanCaption = trimToNull(caption);
    WhatsAppMessageEntity msg = new WhatsAppMessageEntity();
    msg.setCompanyId(companyId);
    msg.setIntegrationId(integration.getId());
    msg.setCustomerId(recipient.customer().getId());
    msg.setSaleId(saleId);
    msg.setRecipientPhone(recipient.normalizedPhone());
    msg.setMessageType(WhatsAppMessageType.DOCUMENT);
    msg.setPurpose(
        purpose != null
            ? purpose
            : (useLatestSalePdf
                ? WhatsAppMessagePurpose.SALES_STATEMENT
                : WhatsAppMessagePurpose.GENERAL));
    msg.setBody(cleanCaption != null ? cleanCaption : validatedMedia.originalFilename());
    msg.setCaption(cleanCaption);
    msg.setStatus(WhatsAppMessageStatus.QUEUED);
    msg.setIdempotencyKey(cleanKey);
    msg.setNextAttemptAt(Instant.now());
    msg.setCreatedBy(actorId);

    return persistAndSchedule(msg, recipient.customer().getColaborador(), validatedMedia, actorId);
  }

  @Transactional
  public WhatsAppMessageResponse queueImageMessage(
      UUID companyId,
      UUID actorId,
      UUID customerId,
      UUID saleId,
      WhatsAppMessagePurpose purpose,
      String caption,
      String idempotencyKey,
      MultipartFile file) {
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new InvalidRequestException("idempotencyKey is required.");
    }
    WhatsAppIntegrationEntity integration =
        integrationService.requireConnectedIntegration(companyId);

    String cleanKey = idempotencyKey.trim();
    Optional<WhatsAppMessageEntity> existing =
        messageRepository.findByCompanyIdAndIdempotencyKey(companyId, cleanKey);
    if (existing.isPresent()) {
      return toSingleResponse(companyId, existing.get());
    }

    ValidatedRecipient recipient =
        policyService.validateAndResolveRecipient(companyId, customerId, false, null, null);
    validateSaleOwnership(companyId, saleId, recipient.customer().getId());

    ValidatedMedia validatedMedia = mediaValidator.validateImage(file);
    String cleanCaption = trimToNull(caption);

    WhatsAppMessageEntity msg = new WhatsAppMessageEntity();
    msg.setCompanyId(companyId);
    msg.setIntegrationId(integration.getId());
    msg.setCustomerId(recipient.customer().getId());
    msg.setSaleId(saleId);
    msg.setRecipientPhone(recipient.normalizedPhone());
    msg.setMessageType(WhatsAppMessageType.IMAGE);
    msg.setPurpose(purpose != null ? purpose : WhatsAppMessagePurpose.GENERAL);
    msg.setBody(cleanCaption != null ? cleanCaption : validatedMedia.originalFilename());
    msg.setCaption(cleanCaption);
    msg.setStatus(WhatsAppMessageStatus.QUEUED);
    msg.setIdempotencyKey(cleanKey);
    msg.setNextAttemptAt(Instant.now());
    msg.setCreatedBy(actorId);

    return persistAndSchedule(msg, recipient.customer().getColaborador(), validatedMedia, actorId);
  }

  @Transactional(readOnly = true)
  public Page<WhatsAppMessageResponse> listMessages(
      UUID companyId,
      UUID customerId,
      UUID saleId,
      WhatsAppMessageStatus status,
      WhatsAppMessagePurpose purpose,
      Pageable pageable) {
    Page<WhatsAppMessageEntity> page =
        messageRepository.search(companyId, customerId, saleId, status, purpose, pageable);
    if (page.isEmpty()) {
      return page.map(m -> WhatsAppMessageResponse.from(m, null, null));
    }
    List<UUID> messageIds = page.getContent().stream().map(WhatsAppMessageEntity::getId).toList();
    Map<UUID, WhatsAppMediaEntity> mediaByMessage =
        mediaRepository.findByCompanyIdAndMessageIdIn(companyId, messageIds).stream()
            .collect(
                Collectors.toMap(
                    WhatsAppMediaEntity::getMessageId, Function.identity(), (a, b) -> a));

    List<UUID> customerIds =
        page.getContent().stream().map(WhatsAppMessageEntity::getCustomerId).distinct().toList();
    Map<UUID, String> customerNames =
        customerRepository.findAllById(customerIds).stream()
            .filter(c -> c.getCompanyId().equals(companyId))
            .collect(Collectors.toMap(CustomerModel::getId, CustomerModel::getColaborador));

    return page.map(
        m ->
            WhatsAppMessageResponse.from(
                m, customerNames.get(m.getCustomerId()), mediaByMessage.get(m.getId())));
  }

  @Transactional(readOnly = true)
  public WhatsAppMessageResponse getMessage(UUID companyId, UUID messageId) {
    WhatsAppMessageEntity entity =
        messageRepository
            .findByIdAndCompanyId(messageId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("WhatsApp message not found"));
    return toSingleResponse(companyId, entity);
  }

  @Transactional(readOnly = true)
  public WhatsAppMessageStatusResponse getMessageStatus(UUID companyId, UUID messageId) {
    WhatsAppMessageEntity entity =
        messageRepository
            .findByIdAndCompanyId(messageId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("WhatsApp message not found"));
    List<WhatsAppMessageStatusEventResponse> history =
        statusRepository
            .findByCompanyIdAndMessageIdOrderByOccurredAtAscCreatedAtAsc(companyId, messageId)
            .stream()
            .map(WhatsAppMessageStatusEventResponse::from)
            .toList();
    return WhatsAppMessageStatusResponse.from(entity, history);
  }

  private WhatsAppMessageResponse persistAndSchedule(
      WhatsAppMessageEntity msg, String customerName, ValidatedMedia validatedMedia, UUID actorId) {
    WhatsAppMessageEntity saved = messageRepository.saveAndFlush(msg);
    WhatsAppMediaEntity mediaEntity = null;
    if (validatedMedia != null) {
      mediaEntity =
          mediaService.storeValidatedMedia(
              saved.getCompanyId(), saved.getId(), actorId, validatedMedia);
    }

    WhatsAppMessageStatusEntity queuedStatus = new WhatsAppMessageStatusEntity();
    queuedStatus.setCompanyId(saved.getCompanyId());
    queuedStatus.setMessageId(saved.getId());
    queuedStatus.setStatus(WhatsAppMessageStatus.QUEUED);
    queuedStatus.setOccurredAt(Instant.now());
    queuedStatus.setDetail("Message persisted in transactional outbox");
    statusRepository.save(queuedStatus);

    auditService.record(
        saved.getCompanyId(),
        actorId,
        AccountType.COMPANY,
        AuditAction.WHATSAPP_MESSAGE_QUEUED,
        "WHATSAPP_MESSAGE",
        saved.getId());

    final UUID dispatchId = saved.getId();
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              outboxProcessor.dispatchAsync(dispatchId);
            }
          });
    } else {
      outboxProcessor.dispatchAsync(dispatchId);
    }

    return WhatsAppMessageResponse.from(saved, customerName, mediaEntity);
  }

  private WhatsAppMessageResponse toSingleResponse(UUID companyId, WhatsAppMessageEntity entity) {
    WhatsAppMediaEntity media =
        mediaRepository.findByCompanyIdAndMessageId(companyId, entity.getId()).orElse(null);
    String customerName =
        customerRepository
            .findByIdAndCompanyId(entity.getCustomerId(), companyId)
            .map(CustomerModel::getColaborador)
            .orElse(null);
    return WhatsAppMessageResponse.from(entity, customerName, media);
  }

  private void validateSaleOwnership(UUID companyId, UUID saleId, UUID customerId) {
    if (saleId != null
        && !salePort.existsSaleOwnedByCompanyAndCustomer(companyId, saleId, customerId)) {
      throw new ResourceNotFoundException("Sale not found for this company and customer");
    }
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
