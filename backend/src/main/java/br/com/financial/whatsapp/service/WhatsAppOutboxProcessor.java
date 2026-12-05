package br.com.financial.whatsapp.service;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.expense.AttachmentStorage;
import br.com.financial.whatsapp.client.WhatsAppCloudClient;
import br.com.financial.whatsapp.client.WhatsAppCloudException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.entity.WhatsAppMediaEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatusEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageType;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.repository.WhatsAppMediaRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageStatusRepository;
import br.com.financial.whatsapp.security.WhatsAppTokenCipher;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class WhatsAppOutboxProcessor {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppOutboxProcessor.class);
  private static final long LEASE_DURATION_SECONDS = 120L;

  private final WhatsAppMessageRepository messageRepository;
  private final WhatsAppIntegrationRepository integrationRepository;
  private final WhatsAppMediaRepository mediaRepository;
  private final WhatsAppMessageStatusRepository statusRepository;
  private final AttachmentStorage attachmentStorage;
  private final WhatsAppCloudClient cloudClient;
  private final WhatsAppTokenCipher tokenCipher;
  private final WhatsAppProperties properties;
  private final AuditService auditService;
  private final TransactionTemplate txTemplate;

  public WhatsAppOutboxProcessor(
      WhatsAppMessageRepository messageRepository,
      WhatsAppIntegrationRepository integrationRepository,
      WhatsAppMediaRepository mediaRepository,
      WhatsAppMessageStatusRepository statusRepository,
      AttachmentStorage attachmentStorage,
      WhatsAppCloudClient cloudClient,
      WhatsAppTokenCipher tokenCipher,
      WhatsAppProperties properties,
      AuditService auditService,
      PlatformTransactionManager transactionManager) {
    this.messageRepository = messageRepository;
    this.integrationRepository = integrationRepository;
    this.mediaRepository = mediaRepository;
    this.statusRepository = statusRepository;
    this.attachmentStorage = attachmentStorage;
    this.cloudClient = cloudClient;
    this.tokenCipher = tokenCipher;
    this.properties = properties;
    this.auditService = auditService;
    this.txTemplate = new TransactionTemplate(transactionManager);
  }

  @Scheduled(fixedDelayString = "${app.whatsapp.outbox-poll-interval-ms:5000}")
  public void pollOutbox() {
    if (!properties.isOutboxEnabled()) {
      return;
    }
    List<UUID> dueIds =
        txTemplate.execute(
            status -> {
              Instant now = Instant.now();
              List<UUID> ids =
                  messageRepository.claimDueOutboxIds(
                      now, Math.max(1, properties.getOutboxBatchSize()));
              for (UUID id : ids) {
                messageRepository
                    .findById(id)
                    .ifPresent(
                        msg -> {
                          msg.setLockedUntil(now.plusSeconds(LEASE_DURATION_SECONDS));
                          messageRepository.save(msg);
                        });
              }
              return ids;
            });
    if (dueIds == null || dueIds.isEmpty()) {
      return;
    }
    for (UUID messageId : dueIds) {
      processMessage(messageId, true);
    }
  }

  @Async("whatsappTaskExecutor")
  public void dispatchAsync(UUID messageId) {
    if (!properties.isOutboxEnabled()) {
      return;
    }
    processMessage(messageId);
  }

  public void processMessage(UUID messageId) {
    processMessage(messageId, false);
  }

  private void processMessage(UUID messageId, boolean leaseAlreadyHeld) {
    DispatchContext context =
        txTemplate.execute(status -> claimForDispatch(messageId, leaseAlreadyHeld));
    if (context == null) {
      return;
    }

    String providerMediaId = context.providerMediaId();
    try {
      if ((context.messageType() == WhatsAppMessageType.DOCUMENT
              || context.messageType() == WhatsAppMessageType.IMAGE)
          && providerMediaId == null) {
        byte[] content = attachmentStorage.load(context.companyId(), context.storageKey());
        providerMediaId =
            cloudClient.uploadMedia(
                context.phoneNumberId(),
                context.accessToken(),
                context.originalFilename(),
                context.contentType(),
                content);
        final String uploadedMediaId = providerMediaId;
        txTemplate.executeWithoutResult(
            status -> {
              mediaRepository
                  .findByCompanyIdAndMessageId(context.companyId(), context.messageId())
                  .ifPresent(
                      media -> {
                        media.setProviderMediaId(uploadedMediaId);
                        media.setUploadedToProviderAt(Instant.now());
                        mediaRepository.save(media);
                      });
            });
      }

      txTemplate.executeWithoutResult(
          status ->
              messageRepository
                  .findById(context.messageId())
                  .ifPresent(
                      msg -> {
                        msg.setProviderRequestStartedAt(Instant.now());
                        messageRepository.save(msg);
                      }));

      String providerMessageId = dispatchToMeta(context, providerMediaId);
      txTemplate.executeWithoutResult(status -> markSent(context.messageId(), providerMessageId));
    } catch (WhatsAppCloudException ex) {
      txTemplate.executeWithoutResult(status -> handleFailure(context.messageId(), ex));
    } catch (RuntimeException ex) {
      log.error("Unexpected error dispatching WhatsApp message {}", messageId, ex);
      WhatsAppCloudException wrapped =
          new WhatsAppCloudException(
              ex.getMessage() != null ? ex.getMessage() : "Unexpected WhatsApp dispatch error",
              false,
              false,
              500,
              ex);
      txTemplate.executeWithoutResult(status -> handleFailure(context.messageId(), wrapped));
    }
  }

  private DispatchContext claimForDispatch(UUID messageId, boolean leaseAlreadyHeld) {
    WhatsAppMessageEntity msg = messageRepository.findByIdForUpdate(messageId).orElse(null);
    if (msg == null) {
      return null;
    }
    if (msg.getStatus() != WhatsAppMessageStatus.QUEUED
        && msg.getStatus() != WhatsAppMessageStatus.RETRYING) {
      return null;
    }
    if (msg.getProviderMessageId() != null && !msg.getProviderMessageId().isBlank()) {
      return null;
    }
    if (msg.isAmbiguousOutcome()) {
      return null;
    }
    Instant now = Instant.now();
    if (!leaseAlreadyHeld && msg.getLockedUntil() != null && msg.getLockedUntil().isAfter(now)) {
      return null;
    }
    msg.setLockedUntil(now.plusSeconds(LEASE_DURATION_SECONDS));
    msg.setLastAttemptAt(now);
    messageRepository.save(msg);

    WhatsAppIntegrationEntity integration =
        integrationRepository.findById(msg.getIntegrationId()).orElse(null);
    if (integration == null
        || !integration.getCompanyId().equals(msg.getCompanyId())
        || integration.getStatus() != WhatsAppIntegrationStatus.CONNECTED) {
      markFailedPermanent(
          msg, "WhatsApp Business integration is disconnected or unavailable.", false);
      return null;
    }

    String accessToken = tokenCipher.decrypt(integration.getAccessTokenCiphertext());
    WhatsAppMediaEntity media = null;
    if (msg.getMessageType() == WhatsAppMessageType.DOCUMENT
        || msg.getMessageType() == WhatsAppMessageType.IMAGE) {
      media =
          mediaRepository.findByCompanyIdAndMessageId(msg.getCompanyId(), msg.getId()).orElse(null);
      if (media == null) {
        markFailedPermanent(msg, "Message attachment metadata not found.", false);
        return null;
      }
    }

    return new DispatchContext(
        msg.getId(),
        msg.getCompanyId(),
        integration.getPhoneNumberId(),
        accessToken,
        msg.getRecipientPhone(),
        msg.getMessageType(),
        msg.getBody(),
        msg.getCaption(),
        msg.getTemplateName(),
        msg.getTemplateLanguage(),
        msg.getTemplateParameters(),
        media != null ? media.getOriginalFilename() : null,
        media != null ? media.getContentType() : null,
        media != null ? media.getStorageKey() : null,
        media != null ? media.getProviderMediaId() : null);
  }

  private String dispatchToMeta(DispatchContext context, String providerMediaId) {
    return switch (context.messageType()) {
      case TEXT ->
          cloudClient.sendTextMessage(
              context.phoneNumberId(),
              context.accessToken(),
              context.recipientPhone(),
              context.body());
      case DOCUMENT ->
          cloudClient.sendDocumentMessage(
              context.phoneNumberId(),
              context.accessToken(),
              context.recipientPhone(),
              providerMediaId,
              context.originalFilename(),
              context.caption());
      case IMAGE ->
          cloudClient.sendImageMessage(
              context.phoneNumberId(),
              context.accessToken(),
              context.recipientPhone(),
              providerMediaId,
              context.caption());
      case TEMPLATE ->
          cloudClient.sendTemplateMessage(
              context.phoneNumberId(),
              context.accessToken(),
              context.recipientPhone(),
              context.templateName(),
              context.templateLanguage(),
              context.templateParameters());
    };
  }

  private void markSent(UUID messageId, String providerMessageId) {
    WhatsAppMessageEntity msg = messageRepository.findById(messageId).orElse(null);
    if (msg == null) {
      return;
    }
    Instant now = Instant.now();
    msg.setProviderMessageId(providerMessageId);
    msg.setStatus(WhatsAppMessageStatus.SENT);
    msg.setSentAt(now);
    msg.setLockedUntil(null);
    msg.setErrorMessage(null);
    messageRepository.save(msg);

    appendStatusHistory(msg, WhatsAppMessageStatus.SENT, now, "Accepted by Meta Cloud API");
    auditService.record(
        msg.getCompanyId(),
        msg.getCreatedBy(),
        AccountType.COMPANY,
        AuditAction.WHATSAPP_MESSAGE_SENT,
        "WHATSAPP_MESSAGE",
        msg.getId());
  }

  private void handleFailure(UUID messageId, WhatsAppCloudException ex) {
    WhatsAppMessageEntity msg = messageRepository.findById(messageId).orElse(null);
    if (msg == null) {
      return;
    }
    String detail = truncate(ex.getMessage(), 990);
    if (ex.isAmbiguousOutcome()) {
      markFailedPermanent(msg, detail, true);
      return;
    }
    if (ex.isTransientError() && msg.getRetryCount() < properties.getMaxRetries()) {
      int nextAttemptNumber = msg.getRetryCount() + 1;
      long base = Math.max(5L, properties.getRetryBaseDelaySeconds());
      long delaySeconds = Math.min(3600L, base * (1L << Math.min(8, nextAttemptNumber - 1)));
      Instant nextAttemptAt = Instant.now().plusSeconds(delaySeconds);

      msg.setRetryCount(nextAttemptNumber);
      msg.setStatus(WhatsAppMessageStatus.RETRYING);
      msg.setNextAttemptAt(nextAttemptAt);
      msg.setLockedUntil(null);
      msg.setErrorMessage(detail);
      messageRepository.save(msg);

      appendStatusHistory(
          msg,
          WhatsAppMessageStatus.RETRYING,
          Instant.now(),
          "Transient error (retry " + nextAttemptNumber + "): " + detail);
      return;
    }
    markFailedPermanent(msg, detail, false);
  }

  private void markFailedPermanent(
      WhatsAppMessageEntity msg, String detail, boolean ambiguousOutcome) {
    Instant now = Instant.now();
    msg.setStatus(WhatsAppMessageStatus.FAILED);
    msg.setFailedAt(now);
    msg.setLockedUntil(null);
    msg.setAmbiguousOutcome(ambiguousOutcome);
    msg.setErrorMessage(truncate(detail, 990));
    messageRepository.save(msg);

    appendStatusHistory(msg, WhatsAppMessageStatus.FAILED, now, detail);
    auditService.record(
        msg.getCompanyId(),
        msg.getCreatedBy(),
        AccountType.COMPANY,
        AuditAction.WHATSAPP_MESSAGE_FAILED,
        "WHATSAPP_MESSAGE",
        msg.getId());
  }

  private void appendStatusHistory(
      WhatsAppMessageEntity msg, WhatsAppMessageStatus status, Instant occurredAt, String detail) {
    WhatsAppMessageStatusEntity entry = new WhatsAppMessageStatusEntity();
    entry.setCompanyId(msg.getCompanyId());
    entry.setMessageId(msg.getId());
    entry.setStatus(status);
    entry.setOccurredAt(occurredAt);
    entry.setDetail(truncate(detail, 990));
    statusRepository.save(entry);
  }

  private static String truncate(String s, int max) {
    if (s == null) {
      return null;
    }
    return s.length() > max ? s.substring(0, max) : s;
  }

  private record DispatchContext(
      UUID messageId,
      UUID companyId,
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      WhatsAppMessageType messageType,
      String body,
      String caption,
      String templateName,
      String templateLanguage,
      List<String> templateParameters,
      String originalFilename,
      String contentType,
      String storageKey,
      String providerMediaId) {}
}
