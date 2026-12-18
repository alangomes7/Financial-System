package br.com.financial.whatsapp.provider;

import br.com.financial.notification.dto.NotificationAttachmentDto;
import br.com.financial.notification.dto.NotificationRequest;
import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.provider.NotificationProvider;
import br.com.financial.storage.FileStorageService;
import br.com.financial.whatsapp.client.WhatsAppClient;
import br.com.financial.whatsapp.entity.WhatsAppIntegration;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import br.com.financial.whatsapp.security.CredentialEncryptionService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class WhatsAppCloudProvider implements NotificationProvider {

  public static final String PROVIDER_NAME = WhatsAppClient.PROVIDER_NAME;

  private final WhatsAppIntegrationRepository whatsAppIntegrationRepository;
  private final CredentialEncryptionService credentialEncryptionService;
  private final WhatsAppClient whatsAppClient;
  private final FileStorageService fileStorageService;
  private final Clock clock;

  @Override
  public String getProviderName() {
    return PROVIDER_NAME;
  }

  @Override
  public boolean supports(NotificationChannel channel) {
    return channel == NotificationChannel.WHATSAPP;
  }

  @Override
  public NotificationResult send(NotificationRequest request) {
    Optional<WhatsAppIntegration> optionalIntegration =
        whatsAppIntegrationRepository.findByCompanyId(request.companyId());
    if (optionalIntegration.isEmpty()) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "WhatsApp Business integration is not configured for this company", null);
    }

    WhatsAppIntegration integration = optionalIntegration.get();
    if (integration.getStatus() != WhatsAppIntegrationStatus.CONNECTED) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME,
          "WhatsApp Business integration is not connected (status=" + integration.getStatus() + ")",
          null);
    }

    if (integration.getTokenExpiresAt() != null
        && integration.getTokenExpiresAt().isBefore(Instant.now(clock))) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "WhatsApp access token has expired", null);
    }

    String accessToken = credentialEncryptionService.decrypt(integration.getEncryptedAccessToken());
    if (!StringUtils.hasText(accessToken)) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "WhatsApp access token is missing", null);
    }

    List<NotificationAttachmentDto> attachments = request.attachments();
    if (attachments == null || attachments.isEmpty()) {
      return whatsAppClient.sendTextMessage(
          integration.getPhoneNumberId(),
          accessToken,
          request.recipientContact(),
          request.message());
    }

    NotificationResult primaryResult = null;
    for (int i = 0; i < attachments.size(); i++) {
      NotificationAttachmentDto attachment = attachments.get(i);
      String caption = i == 0 ? request.message() : null;
      NotificationResult result =
          sendAttachment(
              integration.getPhoneNumberId(),
              accessToken,
              request.recipientContact(),
              attachment,
              caption);
      if (i == 0) {
        primaryResult = result;
      }
      if (!result.success()) {
        return result;
      }
    }

    return primaryResult;
  }

  private NotificationResult sendAttachment(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      NotificationAttachmentDto attachment,
      String caption) {
    String mime =
        attachment.fileType() == null
            ? ""
            : attachment.fileType().trim().toLowerCase(Locale.ROOT);
    if (StringUtils.hasText(attachment.storageKey())) {
      byte[] bytes = fileStorageService.loadAsBytes(attachment.storageKey());
      String mediaId =
          whatsAppClient.uploadMedia(
              phoneNumberId,
              accessToken,
              attachment.fileName(),
              mime.isEmpty() ? "application/octet-stream" : mime,
              bytes);
      if (mime.startsWith("image/")) {
        return whatsAppClient.sendImageMessageByMediaId(
            phoneNumberId, accessToken, recipientPhone, mediaId, caption);
      }
      return whatsAppClient.sendDocumentMessageByMediaId(
          phoneNumberId,
          accessToken,
          recipientPhone,
          mediaId,
          attachment.fileName(),
          caption);
    }
    if (mime.startsWith("image/")) {
      return whatsAppClient.sendImageMessage(
          phoneNumberId, accessToken, recipientPhone, attachment.fileUrl(), caption);
    }
    return whatsAppClient.sendDocumentMessage(
        phoneNumberId,
        accessToken,
        recipientPhone,
        attachment.fileUrl(),
        attachment.fileName(),
        caption);
  }
}
