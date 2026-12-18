package br.com.financial.reminder.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.notification.config.NotificationProperties;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.notification.service.NotificationService;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.MarkReminderSentRequest;
import br.com.financial.reminder.dto.ReminderAttachmentRequest;
import br.com.financial.reminder.dto.ReminderDeliveryResponse;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.dto.UpdateReminderRequest;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderAttachment;
import br.com.financial.reminder.entity.ReminderDelivery;
import br.com.financial.reminder.entity.ReminderTriggerType;
import br.com.financial.reminder.mapper.ReminderMapper;
import br.com.financial.reminder.repository.ReminderAttachmentRepository;
import br.com.financial.reminder.repository.ReminderDeliveryRepository;
import br.com.financial.reminder.repository.ReminderRepository;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.FileValidationService.ValidatedUpload;
import br.com.financial.storage.StorageCategory;
import br.com.financial.storage.StorageProperties;
import br.com.financial.storage.StoredFile;
import br.com.financial.storage.TransactionalStorageCleaner;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ReminderService {

  private static final Set<String> ALLOWED_ATTACHMENT_MIME_TYPES =
      Set.of("application/pdf", "image/jpeg", "image/png", "image/webp");

  private final ReminderRepository reminderRepository;
  private final ReminderAttachmentRepository reminderAttachmentRepository;
  private final ReminderDeliveryRepository reminderDeliveryRepository;
  private final CustomerRepository customerRepository;
  private final InstallmentRepository installmentRepository;
  private final SaleRepository saleRepository;
  private final PaymentRepository paymentRepository;
  private final FinancialStatusService financialStatusService;
  private final CompanySettingsService companySettingsService;
  private final NotificationService notificationService;
  private final NotificationProperties notificationProperties;
  private final ReminderMapper reminderMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final TransactionTemplate transactionTemplate;
  private final FileStorageService fileStorageService;
  private final FileValidationService fileValidationService;
  private final StorageProperties storageProperties;
  private final TransactionalStorageCleaner transactionalStorageCleaner;
  private final Clock clock;

  public record AttachmentContentDownload(
      Resource resource, String fileName, String contentType, long fileSize) {}

  public ReminderResponse createReminder(CreateReminderRequest request) {
    return createReminderWithFiles(request, List.of());
  }

  public ReminderResponse createReminderWithFiles(
      CreateReminderRequest request, List<MultipartFile> files) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<MultipartFile> nonNullFiles = filterNonEmptyFiles(files);
    validateAttachmentCount(0, nonNullFiles.size());
    List<ValidatedUpload> validatedUploads = validateFiles(nonNullFiles);

    UUID createdId =
        transactionTemplate.execute(
            status -> {
              UUID reminderId = createPendingReminder(companyId, request);
              storeValidatedAttachments(companyId, reminderId, validatedUploads);
              return reminderId;
            });

    if (request.sendImmediately()) {
      NotificationChannel resolvedChannel =
          request.channel() != null ? request.channel() : NotificationChannel.WHATSAPP;
      if (resolvedChannel.isExternal()) {
        return markReminderAsSent(createdId, null);
      }
      notificationService.processReminder(companyId, createdId, true);
    }

    return getReminder(createdId);
  }

  @Transactional(readOnly = true)
  public List<ReminderResponse> listReminders(
      NotificationStatus status,
      UUID customerId,
      UUID installmentId,
      ReminderTriggerType triggerType,
      NotificationChannel channel,
      Boolean externalOnly) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    Specification<Reminder> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(cb.equal(root.get("companyId"), companyId));
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (customerId != null) {
            predicates.add(cb.equal(root.get("customerId"), customerId));
          }
          if (installmentId != null) {
            predicates.add(cb.equal(root.get("installmentId"), installmentId));
          }
          if (triggerType != null) {
            predicates.add(cb.equal(root.get("triggerType"), triggerType));
          }
          if (channel != null) {
            predicates.add(cb.equal(root.get("channel"), channel));
          }
          if (externalOnly != null) {
            if (externalOnly) {
              predicates.add(cb.notEqual(root.get("channel"), NotificationChannel.WHATSAPP));
            } else {
              predicates.add(cb.equal(root.get("channel"), NotificationChannel.WHATSAPP));
            }
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    List<Reminder> reminders =
        reminderRepository.findAll(spec, Sort.by(Sort.Order.desc("createdAt")));
    if (reminders.isEmpty()) {
      return List.of();
    }

    List<UUID> reminderIds = reminders.stream().map(Reminder::getId).toList();
    Map<UUID, List<ReminderAttachment>> attachmentsByReminder =
        reminderAttachmentRepository
            .findAllByCompanyIdAndReminderIdInOrderByCreatedAtAsc(companyId, reminderIds)
            .stream()
            .collect(Collectors.groupingBy(ReminderAttachment::getReminderId));
    Map<UUID, List<ReminderDelivery>> deliveriesByReminder =
        reminderDeliveryRepository
            .findAllByCompanyIdAndReminderIdInOrderByAttemptNumberDesc(companyId, reminderIds)
            .stream()
            .collect(Collectors.groupingBy(ReminderDelivery::getReminderId));

    return reminders.stream()
        .map(
            reminder ->
                reminderMapper.toResponse(
                    reminder,
                    attachmentsByReminder.getOrDefault(reminder.getId(), List.of()),
                    deliveriesByReminder.getOrDefault(reminder.getId(), List.of())))
        .toList();
  }

  @Transactional(readOnly = true)
  public ReminderResponse getReminder(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));
    return loadReminderResponse(companyId, reminder);
  }

  @Transactional
  public ReminderResponse updateReminder(UUID id, UpdateReminderRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyIdForUpdate(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    if (reminder.getStatus() != NotificationStatus.PENDING) {
      throw new ConflictException("Only PENDING reminders can be updated");
    }

    if (request.channel() != null) {
      reminder.setChannel(request.channel());
    }
    reminder.setMessage(request.message().trim());
    reminder.setScheduledAt(request.scheduledAt());
    reminder = reminderRepository.save(reminder);

    if (request.attachments() != null) {
      List<ReminderAttachment> existing =
          reminderAttachmentRepository.findAllByCompanyIdAndReminderIdOrderByCreatedAtAsc(
              companyId, id);
      for (ReminderAttachment old : existing) {
        transactionalStorageCleaner.deleteAfterCommit(old.getStorageKey());
      }
      reminderAttachmentRepository.deleteAllByCompanyIdAndReminderId(companyId, id);
      reminderAttachmentRepository.flush();
      saveAttachments(companyId, id, request.attachments());
    }

    return loadReminderResponse(companyId, reminder);
  }

  @Transactional
  public ReminderResponse uploadAttachments(UUID reminderId, List<MultipartFile> files) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<MultipartFile> nonNullFiles = filterNonEmptyFiles(files);
    if (nonNullFiles.isEmpty()) {
      throw new BadRequestException("At least one file must be provided");
    }

    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyIdForUpdate(reminderId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    if (reminder.getStatus() != NotificationStatus.PENDING) {
      throw new ConflictException("Attachments can only be added to PENDING reminders");
    }

    List<ReminderAttachment> existing =
        reminderAttachmentRepository.findAllByCompanyIdAndReminderIdOrderByCreatedAtAsc(
            companyId, reminderId);
    validateAttachmentCount(existing.size(), nonNullFiles.size());
    List<ValidatedUpload> validatedUploads = validateFiles(nonNullFiles);

    storeValidatedAttachments(companyId, reminderId, validatedUploads);
    return loadReminderResponse(companyId, reminder);
  }

  @Transactional
  public ReminderResponse deleteAttachment(UUID reminderId, UUID attachmentId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyIdForUpdate(reminderId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    if (reminder.getStatus() != NotificationStatus.PENDING) {
      throw new ConflictException("Attachments can only be removed from PENDING reminders");
    }

    ReminderAttachment attachment =
        reminderAttachmentRepository
            .findByIdAndCompanyIdAndReminderId(attachmentId, companyId, reminderId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder attachment not found"));

    String storageKey = attachment.getStorageKey();
    reminderAttachmentRepository.delete(attachment);
    reminderAttachmentRepository.flush();
    transactionalStorageCleaner.deleteAfterCommit(storageKey);

    return loadReminderResponse(companyId, reminder);
  }

  @Transactional(readOnly = true)
  public AttachmentContentDownload loadAttachmentContent(UUID reminderId, UUID attachmentId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReminderAttachment attachment =
        reminderAttachmentRepository
            .findByIdAndCompanyIdAndReminderId(attachmentId, companyId, reminderId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder attachment not found"));

    if (!StringUtils.hasText(attachment.getStorageKey())) {
      throw new ResourceNotFoundException("Attachment content is not stored in file storage");
    }

    Resource resource = fileStorageService.loadAsResource(attachment.getStorageKey());
    return new AttachmentContentDownload(
        resource,
        attachment.getFileName(),
        attachment.getFileType(),
        attachment.getFileSize());
  }

  @Transactional
  public ReminderResponse cancelReminder(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyIdForUpdate(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    if (reminder.getStatus() != NotificationStatus.PENDING
        && reminder.getStatus() != NotificationStatus.FAILED) {
      throw new ConflictException("Only PENDING or FAILED reminders can be cancelled");
    }

    reminder.setStatus(NotificationStatus.CANCELLED);
    reminder.setCancelledAt(Instant.now(clock));
    reminder.setNextRetryAt(null);
    reminder = reminderRepository.save(reminder);

    return loadReminderResponse(companyId, reminder);
  }

  public ReminderResponse sendReminderNow(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    notificationService.processReminder(companyId, id, true);
    return getReminder(id);
  }

  public ReminderResponse markReminderAsSent(UUID id, MarkReminderSentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    return transactionTemplate.execute(
        status -> markReminderAsSentInTransaction(companyId, id, request));
  }

  private ReminderResponse markReminderAsSentInTransaction(
      UUID companyId, UUID id, MarkReminderSentRequest request) {
    Reminder reminder =
        reminderRepository
            .findByIdAndCompanyIdForUpdate(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));

    if (!reminder.getChannel().isExternal()) {
      throw new BadRequestException("WhatsApp reminders must be dispatched via /send");
    }

    if (reminder.getStatus() != NotificationStatus.PENDING
        && reminder.getStatus() != NotificationStatus.FAILED) {
      throw new ConflictException("Only PENDING or FAILED reminders can be marked as sent");
    }

    Instant now = Instant.now(clock);
    int attemptNumber = reminderDeliveryRepository.countByReminderId(reminder.getId()) + 1;
    String notes =
        request != null && StringUtils.hasText(request.notes())
            ? request.notes().trim()
            : "Marked as sent externally";

    ReminderDelivery delivery = new ReminderDelivery();
    delivery.setCompanyId(companyId);
    delivery.setReminderId(reminder.getId());
    delivery.setAttemptNumber(attemptNumber);
    delivery.setProviderName("MANUAL_EXTERNAL");
    delivery.setStatus(NotificationStatus.SENT);
    delivery.setProviderResponse(notes);
    delivery.setRetryable(false);
    delivery.setAttemptedAt(now);
    reminderDeliveryRepository.save(delivery);

    reminder.setStatus(NotificationStatus.SENT);
    reminder.setSentAt(now);
    reminder.setErrorMessage(null);
    reminder.setNextRetryAt(null);
    reminder = reminderRepository.save(reminder);

    return loadReminderResponse(companyId, reminder);
  }

  @Transactional(readOnly = true)
  public List<ReminderDeliveryResponse> listDeliveries(UUID reminderId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    if (reminderRepository.findByIdAndCompanyId(reminderId, companyId).isEmpty()) {
      throw new ResourceNotFoundException("Reminder not found");
    }
    return reminderDeliveryRepository
        .findAllByCompanyIdAndReminderIdOrderByAttemptNumberDesc(companyId, reminderId)
        .stream()
        .map(reminderMapper::toDeliveryResponse)
        .toList();
  }

  @Transactional
  public int generateAutomaticRemindersForCurrentCompany() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    return generateAutomaticRemindersForCompany(companyId);
  }

  @Transactional
  public int generateAutomaticRemindersForCompany(UUID companyId) {
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    if (!settings.isAutomaticRemindersEnabled()) {
      return 0;
    }

    ZoneId companyZone = companySettingsService.resolveZoneId(settings);
    Instant now = Instant.now(clock);
    LocalDate today = LocalDate.now(clock.withZone(companyZone));

    List<Sale> confirmedSales =
        saleRepository.findAllByCompanyIdAndStatusOrderBySaleDateDescCreatedAtDesc(
            companyId, SaleStatus.CONFIRMED);
    if (confirmedSales.isEmpty()) {
      return 0;
    }

    Map<UUID, UUID> customerIdBySaleId =
        confirmedSales.stream().collect(Collectors.toMap(Sale::getId, Sale::getCustomerId));
    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdInOrderBySaleIdAscInstallmentNumberAsc(
            companyId, customerIdBySaleId.keySet());
    if (installments.isEmpty()) {
      return 0;
    }

    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, installmentIds);

    Set<UUID> customerIds = Set.copyOf(customerIdBySaleId.values());
    Map<UUID, Customer> customersById =
        customerRepository.findAllByIdInAndCompanyId(customerIds, companyId).stream()
            .collect(Collectors.toMap(Customer::getId, c -> c));

    NotificationChannel targetChannel =
        settings.getDefaultReminderChannel() != null
            ? settings.getDefaultReminderChannel()
            : NotificationChannel.WHATSAPP;

    int generated = 0;
    for (Installment installment : installments) {
      InstallmentFinancialSummary summary =
          financialStatusService.calculateInstallmentStatus(
              installment.getAmount(),
              paidTotals.getOrDefault(installment.getId(), BigDecimal.ZERO),
              installment.getDueDate(),
              today);

      if (summary.status() == InstallmentStatus.PAID) {
        continue;
      }

      if (!isDateEligibleForReminder(installment.getDueDate(), today, settings)) {
        continue;
      }

      UUID customerId = customerIdBySaleId.get(installment.getSaleId());
      Customer customer = customersById.get(customerId);
      if (customer == null || customer.getDeletedAt() != null) {
        continue;
      }
      if (targetChannel.isSystemWhatsApp() && !StringUtils.hasText(customer.getWhatsapp())) {
        continue;
      }

      String idempotencyKey = "AUTO:" + installment.getId() + ":" + today;
      if (reminderRepository.existsByCompanyIdAndIdempotencyKey(companyId, idempotencyKey)) {
        continue;
      }

      long existingAutoCount =
          reminderRepository.countByCompanyIdAndInstallmentIdAndTriggerTypeAndStatusNot(
              companyId,
              installment.getId(),
              ReminderTriggerType.AUTOMATIC,
              NotificationStatus.CANCELLED);
      if (existingAutoCount >= settings.getMaxRemindersPerInstallment()) {
        continue;
      }

      Optional<Reminder> latestAuto =
          reminderRepository
              .findTopByCompanyIdAndInstallmentIdAndTriggerTypeAndStatusNotOrderByCreatedAtDesc(
                  companyId,
                  installment.getId(),
                  ReminderTriggerType.AUTOMATIC,
                  NotificationStatus.CANCELLED);
      if (latestAuto.isPresent()) {
        LocalDate lastAutoDate =
            LocalDate.ofInstant(latestAuto.get().getCreatedAt(), companyZone);
        long daysSinceLast = ChronoUnit.DAYS.between(lastAutoDate, today);
        if (daysSinceLast < settings.getMinimumReminderIntervalDays()) {
          continue;
        }
      }

      Reminder reminder = new Reminder();
      reminder.setCompanyId(companyId);
      reminder.setCustomerId(customerId);
      reminder.setInstallmentId(installment.getId());
      reminder.setChannel(targetChannel);
      reminder.setTriggerType(ReminderTriggerType.AUTOMATIC);
      reminder.setStatus(NotificationStatus.PENDING);
      reminder.setMessage(buildAutomaticMessage(customer, installment, summary, today));
      reminder.setScheduledAt(now);
      reminder.setMaxRetries(notificationProperties.getMaxRetries());
      reminder.setIdempotencyKey(idempotencyKey);
      reminderRepository.save(reminder);
      generated++;
    }

    return generated;
  }

  private UUID createPendingReminder(UUID companyId, CreateReminderRequest request) {
    customerRepository
        .findByIdAndCompanyIdAndDeletedAtIsNull(request.customerId(), companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    if (request.installmentId() != null) {
      Installment installment =
          installmentRepository
              .findByIdAndCompanyId(request.installmentId(), companyId)
              .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));
      Sale sale =
          saleRepository
              .findByIdAndCompanyId(installment.getSaleId(), companyId)
              .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));
      if (!sale.getCustomerId().equals(request.customerId())) {
        throw new BadRequestException("Installment does not belong to the specified customer");
      }
    }

    Reminder reminder = new Reminder();
    reminder.setCompanyId(companyId);
    reminder.setCustomerId(request.customerId());
    reminder.setInstallmentId(request.installmentId());
    reminder.setChannel(
        request.channel() != null ? request.channel() : NotificationChannel.WHATSAPP);
    reminder.setTriggerType(ReminderTriggerType.MANUAL);
    reminder.setStatus(NotificationStatus.PENDING);
    reminder.setMessage(request.message().trim());
    reminder.setScheduledAt(request.scheduledAt());
    reminder.setMaxRetries(notificationProperties.getMaxRetries());
    reminder = reminderRepository.saveAndFlush(reminder);

    if (request.attachments() != null && !request.attachments().isEmpty()) {
      saveAttachments(companyId, reminder.getId(), request.attachments());
    }

    return reminder.getId();
  }

  private List<ReminderAttachment> saveAttachments(
      UUID companyId, UUID reminderId, List<ReminderAttachmentRequest> attachmentRequests) {
    List<ReminderAttachment> entities = new ArrayList<>(attachmentRequests.size());
    for (ReminderAttachmentRequest req : attachmentRequests) {
      String mimeType = req.fileType().trim().toLowerCase(Locale.ROOT);
      if (!ALLOWED_ATTACHMENT_MIME_TYPES.contains(mimeType)) {
        throw new BadRequestException("Unsupported attachment file type: " + req.fileType());
      }
      ReminderAttachment attachment = new ReminderAttachment();
      attachment.setCompanyId(companyId);
      attachment.setReminderId(reminderId);
      attachment.setFileName(req.fileName().trim());
      attachment.setFileUrl(req.fileUrl().trim());
      attachment.setFileType(mimeType);
      attachment.setFileSize(req.fileSize());
      entities.add(attachment);
    }
    return reminderAttachmentRepository.saveAll(entities);
  }

  private static List<MultipartFile> filterNonEmptyFiles(List<MultipartFile> files) {
    if (files == null || files.isEmpty()) {
      return List.of();
    }
    return files.stream().filter(f -> f != null && !f.isEmpty()).toList();
  }

  private void validateAttachmentCount(int existingCount, int incomingCount) {
    int maxAttachments = Math.max(1, storageProperties.getMaxReminderAttachments());
    if (existingCount + incomingCount > maxAttachments) {
      throw new BadRequestException(
          "A reminder can have at most " + maxAttachments + " attachments");
    }
  }

  private List<ValidatedUpload> validateFiles(List<MultipartFile> files) {
    List<ValidatedUpload> validated = new ArrayList<>(files.size());
    for (MultipartFile file : files) {
      validated.add(fileValidationService.validateReminderAttachment(file));
    }
    return validated;
  }

  private void storeValidatedAttachments(
      UUID companyId, UUID reminderId, List<ValidatedUpload> uploads) {
    if (uploads.isEmpty()) {
      return;
    }
    List<ReminderAttachment> entities = new ArrayList<>(uploads.size());
    for (ValidatedUpload upload : uploads) {
      StoredFile stored =
          fileStorageService.store(
              companyId,
              StorageCategory.REMINDER_ATTACHMENTS,
              upload.sanitizedFileName(),
              upload.detectedContentType(),
              upload.bytes());
      transactionalStorageCleaner.deleteOnRollback(stored.storageKey());

      UUID attachmentId = UUID.randomUUID();
      ReminderAttachment attachment = new ReminderAttachment();
      attachment.setId(attachmentId);
      attachment.setCompanyId(companyId);
      attachment.setReminderId(reminderId);
      attachment.setFileName(upload.sanitizedFileName());
      attachment.setFileType(upload.detectedContentType());
      attachment.setFileSize(upload.size());
      attachment.setStorageKey(stored.storageKey());
      attachment.setFileUrl(
          "/api/reminders/" + reminderId + "/attachments/" + attachmentId + "/content");
      entities.add(attachment);
    }
    reminderAttachmentRepository.saveAll(entities);
  }

  private ReminderResponse loadReminderResponse(UUID companyId, Reminder reminder) {
    List<ReminderAttachment> attachments =
        reminderAttachmentRepository.findAllByCompanyIdAndReminderIdOrderByCreatedAtAsc(
            companyId, reminder.getId());
    List<ReminderDelivery> deliveries =
        reminderDeliveryRepository.findAllByCompanyIdAndReminderIdOrderByAttemptNumberDesc(
            companyId, reminder.getId());
    return reminderMapper.toResponse(reminder, attachments, deliveries);
  }

  private static boolean isDateEligibleForReminder(
      LocalDate dueDate, LocalDate today, CompanySettings settings) {
    if (!dueDate.isBefore(today)) {
      return !dueDate.isAfter(today.plusDays(settings.getReminderDaysBefore()));
    }
    long daysOverdue = ChronoUnit.DAYS.between(dueDate, today);
    long minDaysAfter = Math.max(1, settings.getReminderDaysAfter());
    return daysOverdue >= minDaysAfter;
  }

  private static String buildAutomaticMessage(
      Customer customer,
      Installment installment,
      InstallmentFinancialSummary summary,
      LocalDate today) {
    if (installment.getDueDate().isBefore(today)) {
      return String.format(
          "Hello %s, your installment #%d of R$ %s was due on %s and remains unpaid.",
          customer.getName(),
          installment.getInstallmentNumber(),
          summary.outstandingBalance().toPlainString(),
          installment.getDueDate());
    }
    return String.format(
        "Hello %s, reminder that your installment #%d of R$ %s is due on %s.",
        customer.getName(),
        installment.getInstallmentNumber(),
        summary.outstandingBalance().toPlainString(),
        installment.getDueDate());
  }
}
