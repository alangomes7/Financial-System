package br.com.financial.notification.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.notification.config.NotificationProperties;
import br.com.financial.notification.dto.NotificationAttachmentDto;
import br.com.financial.notification.dto.NotificationRequest;
import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.notification.provider.NotificationProvider;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderAttachment;
import br.com.financial.reminder.entity.ReminderDelivery;
import br.com.financial.reminder.repository.ReminderAttachmentRepository;
import br.com.financial.reminder.repository.ReminderDeliveryRepository;
import br.com.financial.reminder.repository.ReminderRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

  private final List<NotificationProvider> providers;
  private final NotificationProperties notificationProperties;
  private final ReminderRepository reminderRepository;
  private final ReminderAttachmentRepository reminderAttachmentRepository;
  private final ReminderDeliveryRepository reminderDeliveryRepository;
  private final CustomerRepository customerRepository;
  private final Clock clock;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Optional<ReminderDelivery> processReminder(
      UUID companyId, UUID reminderId, boolean manualTrigger) {
    Reminder reminder =
        (companyId != null
                ? reminderRepository.findByIdAndCompanyIdForUpdate(reminderId, companyId)
                : reminderRepository.findByIdForUpdate(reminderId))
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    Instant now = Instant.now(clock);
    if (reminder.getChannel().isExternal()) {
      if (manualTrigger) {
        throw new BadRequestException(
            "Non-WhatsApp reminders are handled externally. Use mark-sent to record manual delivery.");
      }
      return Optional.empty();
    }

    if (!isEligibleForDispatch(reminder, manualTrigger, now)) {
      return Optional.empty();
    }

    UUID tenantId = reminder.getCompanyId();
    reminder.setStatus(NotificationStatus.PROCESSING);
    reminder = reminderRepository.saveAndFlush(reminder);

    NotificationProvider provider = resolveProvider();
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(reminder.getCustomerId(), tenantId)
            .orElse(null);

    List<ReminderAttachment> attachments =
        reminderAttachmentRepository.findAllByCompanyIdAndReminderIdOrderByCreatedAtAsc(
            tenantId, reminder.getId());

    NotificationResult result = dispatchViaProvider(provider, reminder, customer, attachments, tenantId);

    int attemptNumber = reminderDeliveryRepository.countByReminderId(reminder.getId()) + 1;
    ReminderDelivery delivery = new ReminderDelivery();
    delivery.setCompanyId(tenantId);
    delivery.setReminderId(reminder.getId());
    delivery.setAttemptNumber(attemptNumber);
    delivery.setProviderName(result.providerName());
    delivery.setStatus(result.status());
    delivery.setExternalMessageId(result.externalMessageId());
    delivery.setProviderResponse(result.providerResponse());
    delivery.setErrorMessage(result.errorMessage());
    delivery.setRetryable(result.retryable());
    delivery.setAttemptedAt(now);
    delivery = reminderDeliveryRepository.save(delivery);

    if (result.success()) {
      reminder.setStatus(NotificationStatus.SENT);
      reminder.setSentAt(now);
      reminder.setExternalMessageId(result.externalMessageId());
      reminder.setErrorMessage(null);
      reminder.setNextRetryAt(null);
    } else {
      int nextRetryCount = reminder.getRetryCount() + 1;
      reminder.setRetryCount(nextRetryCount);
      reminder.setStatus(NotificationStatus.FAILED);
      reminder.setErrorMessage(result.errorMessage());
      if (result.retryable() && nextRetryCount < reminder.getMaxRetries()) {
        reminder.setNextRetryAt(
            now.plusSeconds(Math.max(1L, notificationProperties.getRetryDelaySeconds())));
      } else {
        reminder.setNextRetryAt(null);
      }
    }

    reminderRepository.save(reminder);
    return Optional.of(delivery);
  }

  @Transactional
  public Reminder updateDeliveryStatus(
      UUID companyId, UUID reminderId, NotificationStatus targetStatus) {
    if (targetStatus != NotificationStatus.DELIVERED && targetStatus != NotificationStatus.READ) {
      throw new BadRequestException("Target delivery status must be DELIVERED or READ");
    }

    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyIdForUpdate(reminderId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    Instant now = Instant.now(clock);
    if (targetStatus == NotificationStatus.DELIVERED) {
      if (reminder.getStatus() != NotificationStatus.SENT) {
        throw new ConflictException("Only SENT reminders can transition to DELIVERED");
      }
      reminder.setStatus(NotificationStatus.DELIVERED);
      reminder.setDeliveredAt(now);
    } else {
      if (reminder.getStatus() != NotificationStatus.SENT
          && reminder.getStatus() != NotificationStatus.DELIVERED) {
        throw new ConflictException("Only SENT or DELIVERED reminders can transition to READ");
      }
      reminder.setStatus(NotificationStatus.READ);
      if (reminder.getDeliveredAt() == null) {
        reminder.setDeliveredAt(now);
      }
      reminder.setReadAt(now);
    }

    List<ReminderDelivery> deliveries =
        reminderDeliveryRepository.findAllByCompanyIdAndReminderIdOrderByAttemptNumberDesc(
            companyId, reminderId);
    if (!deliveries.isEmpty()) {
      ReminderDelivery latest = deliveries.getFirst();
      latest.setStatus(targetStatus);
      if (targetStatus == NotificationStatus.DELIVERED) {
        latest.setDeliveredAt(now);
      } else {
        if (latest.getDeliveredAt() == null) {
          latest.setDeliveredAt(now);
        }
        latest.setReadAt(now);
      }
      reminderDeliveryRepository.save(latest);
    }

    return reminderRepository.save(reminder);
  }

  private NotificationResult dispatchViaProvider(
      NotificationProvider provider,
      Reminder reminder,
      Customer customer,
      List<ReminderAttachment> attachments,
      UUID tenantId) {
    if (customer == null) {
      return NotificationResult.failedPermanent(
          provider.getProviderName(), "Customer record not found", null);
    }

    String recipientContact = resolveRecipientContact(reminder.getChannel(), customer);
    if (!StringUtils.hasText(recipientContact)) {
      return NotificationResult.failedPermanent(
          provider.getProviderName(),
          "Customer has no contact configured for channel " + reminder.getChannel(),
          null);
    }

    if (!provider.supports(reminder.getChannel())) {
      return NotificationResult.failedPermanent(
          provider.getProviderName(),
          "Provider " + provider.getProviderName() + " does not support " + reminder.getChannel(),
          null);
    }

    List<NotificationAttachmentDto> attachmentDtos =
        attachments.stream()
            .map(
                a ->
                    new NotificationAttachmentDto(
                        a.getFileName(),
                        a.getFileUrl(),
                        a.getFileType(),
                        a.getFileSize(),
                        a.getStorageKey()))
            .toList();

    NotificationRequest request =
        new NotificationRequest(
            tenantId,
            reminder.getId(),
            reminder.getChannel(),
            customer.getName(),
            recipientContact,
            reminder.getMessage(),
            attachmentDtos);

    try {
      return provider.send(request);
    } catch (RuntimeException ex) {
      log.error(
          "Unexpected error calling notification provider {} for reminder {}",
          provider.getProviderName(),
          reminder.getId(),
          ex);
      return NotificationResult.failedTemporary(provider.getProviderName(), ex.getMessage(), null);
    }
  }

  private NotificationProvider resolveProvider() {
    String configured = notificationProperties.getProvider();
    String target = configured == null ? "MOCK" : configured.trim().toUpperCase(Locale.ROOT);
    return providers.stream()
        .filter(p -> p.getProviderName().equalsIgnoreCase(target))
        .findFirst()
        .orElseThrow(
            () -> new IllegalStateException("No NotificationProvider registered for: " + target));
  }

  private static boolean isEligibleForDispatch(
      Reminder reminder, boolean manualTrigger, Instant now) {
    NotificationStatus status = reminder.getStatus();
    if (status == NotificationStatus.CANCELLED) {
      if (manualTrigger) {
        throw new ConflictException("Cancelled reminders cannot be sent");
      }
      return false;
    }
    if (status == NotificationStatus.PROCESSING
        || status == NotificationStatus.SENT
        || status == NotificationStatus.DELIVERED
        || status == NotificationStatus.READ) {
      if (manualTrigger) {
        throw new ConflictException("Reminder has already been processed");
      }
      return false;
    }
    if (status == NotificationStatus.FAILED) {
      if (reminder.getRetryCount() >= reminder.getMaxRetries()
          || (!manualTrigger
              && (reminder.getNextRetryAt() == null || reminder.getNextRetryAt().isAfter(now)))) {
        if (manualTrigger) {
          throw new ConflictException("Reminder has exceeded retry limit");
        }
        return false;
      }
      if (manualTrigger && reminder.getNextRetryAt() == null) {
        throw new ConflictException("Reminder failed permanently and cannot be retried");
      }
      return true;
    }

    // PENDING
    if (!manualTrigger
        && reminder.getScheduledAt() != null
        && reminder.getScheduledAt().isAfter(now)) {
      return false;
    }
    return true;
  }

  private static String resolveRecipientContact(NotificationChannel channel, Customer customer) {
    return switch (channel) {
      case WHATSAPP, SMS -> customer.getWhatsapp();
      case EXTERNAL, EMAIL -> null;
    };
  }
}
