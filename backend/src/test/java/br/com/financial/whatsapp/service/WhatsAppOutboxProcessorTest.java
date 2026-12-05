package br.com.financial.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditService;
import br.com.financial.expense.AttachmentStorage;
import br.com.financial.whatsapp.client.WhatsAppCloudClient;
import br.com.financial.whatsapp.client.WhatsAppCloudException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageType;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.repository.WhatsAppMediaRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageRepository;
import br.com.financial.whatsapp.repository.WhatsAppMessageStatusRepository;
import br.com.financial.whatsapp.security.WhatsAppTokenCipher;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class WhatsAppOutboxProcessorTest {

  private WhatsAppMessageRepository messageRepository;
  private WhatsAppIntegrationRepository integrationRepository;
  private WhatsAppMediaRepository mediaRepository;
  private WhatsAppMessageStatusRepository statusRepository;
  private AttachmentStorage attachmentStorage;
  private WhatsAppCloudClient cloudClient;
  private WhatsAppTokenCipher tokenCipher;
  private WhatsAppProperties properties;
  private AuditService auditService;
  private WhatsAppOutboxProcessor processor;

  private UUID companyId;
  private UUID messageId;
  private WhatsAppMessageEntity message;
  private WhatsAppIntegrationEntity integration;

  @BeforeEach
  void setUp() {
    messageRepository = mock(WhatsAppMessageRepository.class);
    integrationRepository = mock(WhatsAppIntegrationRepository.class);
    mediaRepository = mock(WhatsAppMediaRepository.class);
    statusRepository = mock(WhatsAppMessageStatusRepository.class);
    attachmentStorage = mock(AttachmentStorage.class);
    cloudClient = mock(WhatsAppCloudClient.class);
    properties = new WhatsAppProperties();
    byte[] raw = new byte[32];
    new SecureRandom().nextBytes(raw);
    properties.setTokenEncryptionKey(Base64.getEncoder().encodeToString(raw));
    properties.setMaxRetries(3);
    properties.setRetryBaseDelaySeconds(30);
    tokenCipher = new WhatsAppTokenCipher(properties);
    auditService = mock(AuditService.class);

    PlatformTransactionManager noOpTxManager =
        new PlatformTransactionManager() {
          @Override
          public TransactionStatus getTransaction(TransactionDefinition definition) {
            return new SimpleTransactionStatus();
          }

          @Override
          public void commit(TransactionStatus status) {}

          @Override
          public void rollback(TransactionStatus status) {}
        };

    processor =
        new WhatsAppOutboxProcessor(
            messageRepository,
            integrationRepository,
            mediaRepository,
            statusRepository,
            attachmentStorage,
            cloudClient,
            tokenCipher,
            properties,
            auditService,
            noOpTxManager);

    companyId = UUID.randomUUID();
    messageId = UUID.randomUUID();
    UUID integrationId = UUID.randomUUID();

    integration = new WhatsAppIntegrationEntity();
    integration.setId(integrationId);
    integration.setCompanyId(companyId);
    integration.setPhoneNumberId("pn-1");
    integration.setBusinessAccountId("waba-1");
    integration.setStatus(WhatsAppIntegrationStatus.CONNECTED);
    integration.setAccessTokenCiphertext(tokenCipher.encrypt("access-token"));

    message = new WhatsAppMessageEntity();
    message.setId(messageId);
    message.setCompanyId(companyId);
    message.setIntegrationId(integrationId);
    message.setCustomerId(UUID.randomUUID());
    message.setRecipientPhone("5511999991111");
    message.setMessageType(WhatsAppMessageType.TEXT);
    message.setBody("Oi");
    message.setStatus(WhatsAppMessageStatus.QUEUED);

    when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
    when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
    when(integrationRepository.findById(integrationId)).thenReturn(Optional.of(integration));
    when(messageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void marksSentWhenMetaReturnsProviderMessageId() {
    when(cloudClient.sendTextMessage("pn-1", "access-token", "5511999991111", "Oi"))
        .thenReturn("wamid.999");

    processor.processMessage(messageId);

    assertThat(message.getStatus()).isEqualTo(WhatsAppMessageStatus.SENT);
    assertThat(message.getProviderMessageId()).isEqualTo("wamid.999");
    assertThat(message.getSentAt()).isNotNull();
    verify(statusRepository).save(any());
  }

  @Test
  void schedulesRetryOnTransientError() {
    when(cloudClient.sendTextMessage("pn-1", "access-token", "5511999991111", "Oi"))
        .thenThrow(new WhatsAppCloudException("rate limit", true, false, 429));

    processor.processMessage(messageId);

    assertThat(message.getStatus()).isEqualTo(WhatsAppMessageStatus.RETRYING);
    assertThat(message.getRetryCount()).isEqualTo(1);
    assertThat(message.getNextAttemptAt()).isNotNull();
  }

  @Test
  void marksFailedWithoutRetryOnAmbiguousTimeoutToPreventDuplicates() {
    when(cloudClient.sendTextMessage("pn-1", "access-token", "5511999991111", "Oi"))
        .thenThrow(new WhatsAppCloudException("read timed out", false, true, 504));

    processor.processMessage(messageId);

    assertThat(message.getStatus()).isEqualTo(WhatsAppMessageStatus.FAILED);
    assertThat(message.isAmbiguousOutcome()).isTrue();
    assertThat(message.getRetryCount()).isZero();
  }

  @Test
  void skipsDuplicateDispatchWhenActiveLeaseIsHeld() {
    message.setLockedUntil(java.time.Instant.now().plusSeconds(60));

    processor.processMessage(messageId);

    verify(cloudClient, org.mockito.Mockito.never()).sendTextMessage(any(), any(), any(), any());
  }
}
