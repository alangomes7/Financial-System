package br.com.financial.notification;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.company.CompanyModel;
import br.com.financial.company.CompanyRepository;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.expense.AttachmentDownload;
import br.com.financial.expense.AttachmentProperties;
import br.com.financial.expense.AttachmentStorage;
import br.com.financial.sale.*;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ReminderService {
  static final int MAX_ATTACHMENTS_PER_REMINDER = 10;
  private static final int MAX_MESSAGE_LENGTH = 4096;
  private static final ZoneId DEFAULT_BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final DateTimeFormatter BR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

  private static final Map<String, Set<String>> ALLOWED_ATTACHMENT_TYPES =
      Map.of(
          "application/pdf", Set.of(".pdf"),
          "image/jpeg", Set.of(".jpg", ".jpeg"),
          "image/png", Set.of(".png"));

  private final ReminderRepository reminders;
  private final ReminderRuleRepository rules;
  private final ReminderDeliveryAttemptRepository attempts;
  private final ReminderAttachmentRepository attachments;
  private final NotificationPreferenceRepository preferences;
  private final SaleRepository sales;
  private final AccountReceivableRepository receivables;
  private final CustomerRepository customers;
  private final CompanyRepository companies;
  private final AttachmentStorage attachmentStorage;
  private final AttachmentProperties attachmentProperties;
  private final WhatsAppClient whatsAppClient;
  private final WhatsAppProperties whatsAppProperties;
  private final AuditService auditService;
  private final JavaMailSender mailSender;
  private final boolean emailEnabled;
  private final boolean processingEnabled;

  @Autowired
  public ReminderService(
      ReminderRepository reminders,
      ReminderRuleRepository rules,
      ReminderDeliveryAttemptRepository attempts,
      ReminderAttachmentRepository attachments,
      NotificationPreferenceRepository preferences,
      SaleRepository sales,
      AccountReceivableRepository receivables,
      CustomerRepository customers,
      CompanyRepository companies,
      AttachmentStorage attachmentStorage,
      AttachmentProperties attachmentProperties,
      WhatsAppClient whatsAppClient,
      WhatsAppProperties whatsAppProperties,
      AuditService auditService,
      ObjectProvider<JavaMailSender> mailSenderProvider,
      @Value("${app.notifications.email.enabled:false}") boolean emailEnabled,
      @Value("${app.notifications.processing-enabled:false}") boolean processingEnabled) {
    this(
        reminders,
        rules,
        attempts,
        attachments,
        preferences,
        sales,
        receivables,
        customers,
        companies,
        attachmentStorage,
        attachmentProperties,
        whatsAppClient,
        whatsAppProperties,
        auditService,
        mailSenderProvider.getIfAvailable(),
        emailEnabled,
        processingEnabled);
  }

  ReminderService(
      ReminderRepository reminders,
      ReminderRuleRepository rules,
      ReminderDeliveryAttemptRepository attempts,
      ReminderAttachmentRepository attachments,
      NotificationPreferenceRepository preferences,
      SaleRepository sales,
      AccountReceivableRepository receivables,
      CustomerRepository customers,
      CompanyRepository companies,
      AttachmentStorage attachmentStorage,
      AttachmentProperties attachmentProperties,
      WhatsAppClient whatsAppClient,
      WhatsAppProperties whatsAppProperties,
      AuditService auditService,
      JavaMailSender mailSender,
      boolean emailEnabled,
      boolean processingEnabled) {
    this.reminders = reminders;
    this.rules = rules;
    this.attempts = attempts;
    this.attachments = attachments;
    this.preferences = preferences;
    this.sales = sales;
    this.receivables = receivables;
    this.customers = customers;
    this.companies = companies;
    this.attachmentStorage = attachmentStorage;
    this.attachmentProperties = attachmentProperties;
    this.whatsAppClient = whatsAppClient;
    this.whatsAppProperties = whatsAppProperties;
    this.auditService = auditService;
    this.mailSender = mailSender;
    this.emailEnabled = emailEnabled;
    this.processingEnabled = processingEnabled;
  }

  // ---------------------------------------------------------------------------
  // WhatsApp Reminders Module
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public ReminderConfigResponse getConfig() {
    return new ReminderConfigResponse(
        whatsAppClient.isConfigured(),
        attachmentProperties.getMaxSizeBytes(),
        MAX_ATTACHMENTS_PER_REMINDER,
        List.of("application/pdf", "image/jpeg", "image/png"));
  }

  @Transactional(readOnly = true)
  public ReminderComposeContextResponse composeContext(
      UUID companyId, UUID saleId, UUID receivableId) {
    SaleModel sale =
        sales
            .findWithCustomerByIdAndCompanyId(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));
    CustomerModel customer = sale.getCustomer();
    CompanyModel company = companies.findById(companyId).orElse(null);
    String companyName = resolveCompanyName(company);
    LocalDate today = LocalDate.now(resolveCompanyZone(companyId));

    List<AccountReceivableModel> saleReceivables =
        receivables.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId);

    AccountReceivableModel targetReceivable = null;
    if (receivableId != null) {
      targetReceivable =
          saleReceivables.stream()
              .filter(r -> r.getId().equals(receivableId))
              .findFirst()
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Receivable not found for this sale: " + receivableId));
    }

    BigDecimal saleAllocated =
        saleReceivables.stream()
            .map(AccountReceivableModel::getAllocatedAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal saleOutstanding =
        saleReceivables.isEmpty()
            ? (sale.getStatus() == SaleStatus.CANCELLED || sale.getStatus() == SaleStatus.REFUNDED
                ? BigDecimal.ZERO
                : sale.getTotalAmount())
            : saleReceivables.stream()
                .map(AccountReceivableModel::getOutstandingAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

    List<ReminderComposeContextResponse.InstallmentOption> openInstallments =
        saleReceivables.stream()
            .filter(
                r ->
                    (r.getStatus() == ReceivableStatus.OPEN
                            || r.getStatus() == ReceivableStatus.PARTIALLY_PAID)
                        && r.getOutstandingAmount().signum() > 0)
            .map(
                r -> {
                  boolean overdue = r.getDueDate().isBefore(today);
                  ReceivableStatus effective = overdue ? ReceivableStatus.OVERDUE : r.getStatus();
                  return new ReminderComposeContextResponse.InstallmentOption(
                      r.getId(),
                      r.getInstallmentNumber(),
                      r.getInstallmentCount(),
                      r.getDueDate(),
                      moneyString(r.getOriginalAmount()),
                      moneyString(r.getAllocatedAmount()),
                      moneyString(r.getOutstandingAmount()),
                      effective,
                      overdue);
                })
            .toList();

    BigDecimal suggestedAmount =
        targetReceivable != null ? targetReceivable.getOutstandingAmount() : saleOutstanding;
    LocalDate suggestedDueDate =
        targetReceivable != null
            ? targetReceivable.getDueDate()
            : openInstallments.stream()
                .map(ReminderComposeContextResponse.InstallmentOption::dueDate)
                .min(LocalDate::compareTo)
                .orElse(sale.getSaleDate());

    String suggestedMessage =
        buildSuggestedMessage(
            customer.getColaborador(), suggestedAmount, suggestedDueDate, companyName);

    return new ReminderComposeContextResponse(
        customer.getId(),
        customer.getColaborador(),
        customer.getNumeroContato(),
        WhatsAppPhoneNormalizer.tryNormalize(
            customer.getNumeroContato(), whatsAppProperties.getDefaultCountryCode()),
        companyName,
        sale.getId(),
        sale.getSaleDate(),
        moneyString(sale.getTotalAmount()),
        moneyString(saleAllocated),
        moneyString(saleOutstanding),
        sale.getStatus(),
        targetReceivable != null ? targetReceivable.getId() : null,
        targetReceivable != null ? targetReceivable.getInstallmentNumber() : null,
        targetReceivable != null ? targetReceivable.getInstallmentCount() : null,
        targetReceivable != null ? moneyString(targetReceivable.getOriginalAmount()) : null,
        targetReceivable != null ? moneyString(targetReceivable.getAllocatedAmount()) : null,
        targetReceivable != null ? moneyString(targetReceivable.getOutstandingAmount()) : null,
        suggestedDueDate,
        openInstallments,
        suggestedMessage,
        whatsAppClient.isConfigured(),
        attachmentProperties.getMaxSizeBytes(),
        MAX_ATTACHMENTS_PER_REMINDER);
  }

  @Transactional
  public ReminderResponse createAndOptionallySendWhatsAppReminder(
      UUID companyId,
      UUID saleId,
      UUID receivableId,
      String message,
      boolean sendNow,
      List<MultipartFile> files,
      UUID actorId) {
    SaleModel sale =
        sales
            .findWithCustomerByIdAndCompanyId(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));
    if (sale.getStatus() == SaleStatus.CANCELLED || sale.getStatus() == SaleStatus.REFUNDED) {
      throw new BusinessRuleException(
          "Não é possível criar lembrete para uma venda cancelada ou estornada.");
    }

    CustomerModel customer = sale.getCustomer();
    if (!customer.isActive()) {
      throw new BusinessRuleException("Não é possível enviar lembrete para um cliente inativo.");
    }

    String normalizedPhone =
        WhatsAppPhoneNormalizer.normalize(
            customer.getNumeroContato(), whatsAppProperties.getDefaultCountryCode());

    String normalizedMessage = validateMessage(message);

    AccountReceivableModel targetReceivable = null;
    if (receivableId != null) {
      targetReceivable =
          receivables
              .findWithSaleAndCustomerByIdAndCompanyId(receivableId, companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Receivable not found with ID: " + receivableId));
      if (!targetReceivable.getSale().getId().equals(saleId)) {
        throw new InvalidRequestException("A parcela informada não pertence à venda selecionada.");
      }
      if (targetReceivable.getStatus() == ReceivableStatus.CANCELLED
          || targetReceivable.getStatus() == ReceivableStatus.WRITTEN_OFF) {
        throw new BusinessRuleException(
            "Não é possível enviar lembrete para uma parcela cancelada ou baixada.");
      }
    }

    List<PreparedAttachment> preparedAttachments = validateAndPrepareAttachments(files);

    ReminderModel reminder = new ReminderModel();
    reminder.setCompanyId(companyId);
    reminder.setCustomer(customer);
    reminder.setSale(sale);
    reminder.setReceivable(targetReceivable);
    reminder.setChannel(NotificationChannel.WHATSAPP);
    reminder.setRecipientPhone(normalizedPhone);
    reminder.setMessageContent(normalizedMessage);
    reminder.setScheduledAt(Instant.now());
    reminder.setStatus(sendNow ? ReminderStatus.PENDING : ReminderStatus.DRAFT);
    reminder.setDeduplicationKey("WHATSAPP_MANUAL:" + UUID.randomUUID());
    reminder.setCreatedBy(actorId);
    ReminderModel savedReminder = reminders.save(reminder);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.REMINDER_CREATED,
        "REMINDER",
        savedReminder.getId());

    List<ReminderAttachmentModel> savedAttachments = new ArrayList<>();
    for (PreparedAttachment prepared : preparedAttachments) {
      attachmentStorage.store(companyId, prepared.storageKey(), prepared.content());

      ReminderAttachmentModel att = new ReminderAttachmentModel();
      att.setCompanyId(companyId);
      att.setReminder(savedReminder);
      att.setOriginalFilename(prepared.originalFilename());
      att.setContentType(prepared.contentType());
      att.setFileSize(prepared.content().length);
      att.setStorageKey(prepared.storageKey());
      att.setUploadedBy(actorId);
      ReminderAttachmentModel savedAtt = attachments.save(att);
      savedAttachments.add(savedAtt);

      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.REMINDER_ATTACHMENT_UPLOADED,
          "REMINDER_ATTACHMENT",
          savedAtt.getId());
    }

    if (sendNow) {
      deliverWhatsApp(savedReminder, savedAttachments, actorId);
    }

    return response(companyId, savedReminder, savedAttachments);
  }

  @Transactional
  public ReminderResponse sendExistingWhatsAppReminder(
      UUID companyId, UUID reminderId, UUID actorId) {
    ReminderModel reminder =
        reminders
            .findWithDetailsByIdAndCompanyId(reminderId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Reminder not found with ID: " + reminderId));
    if (reminder.getChannel() != NotificationChannel.WHATSAPP) {
      throw new BusinessRuleException("Este lembrete não utiliza o canal WhatsApp.");
    }
    if (reminder.getStatus() != ReminderStatus.DRAFT
        && reminder.getStatus() != ReminderStatus.FAILED) {
      throw new BusinessRuleException(
          "Apenas lembretes em rascunho ou com falha podem ser enviados manualmente.");
    }
    if (!reminder.getCustomer().isActive()) {
      throw new BusinessRuleException("Não é possível enviar lembrete para um cliente inativo.");
    }

    String normalizedPhone =
        WhatsAppPhoneNormalizer.normalize(
            reminder.getRecipientPhone() != null
                ? reminder.getRecipientPhone()
                : reminder.getCustomer().getNumeroContato(),
            whatsAppProperties.getDefaultCountryCode());
    reminder.setRecipientPhone(normalizedPhone);
    validateMessage(reminder.getMessageContent());

    List<ReminderAttachmentModel> reminderAttachments =
        attachments.findByCompanyIdAndReminderIdOrderByCreatedAtAsc(companyId, reminderId);
    deliverWhatsApp(reminder, reminderAttachments, actorId);
    return response(companyId, reminder, reminderAttachments);
  }

  @Transactional(readOnly = true)
  public Page<ReminderResponse> searchHistory(
      UUID companyId,
      UUID customerId,
      UUID saleId,
      UUID receivableId,
      NotificationChannel channel,
      ReminderStatus status,
      String search,
      Pageable pageable) {
    return reminders
        .searchReminders(
            companyId,
            customerId,
            saleId,
            receivableId,
            channel,
            status,
            trimToNull(search),
            pageable)
        .map(r -> response(companyId, r));
  }

  @Transactional(readOnly = true)
  public ReminderResponse getReminder(UUID companyId, UUID reminderId) {
    ReminderModel reminder =
        reminders
            .findWithDetailsByIdAndCompanyId(reminderId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Reminder not found with ID: " + reminderId));
    return response(companyId, reminder);
  }

  @Transactional(readOnly = true)
  public AttachmentDownload downloadAttachment(UUID companyId, UUID reminderId, UUID attachmentId) {
    ReminderAttachmentModel attachment =
        attachments
            .findByIdAndReminderIdAndCompanyId(attachmentId, reminderId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Reminder attachment not found: " + attachmentId));
    byte[] content = attachmentStorage.load(companyId, attachment.getStorageKey());
    return new AttachmentDownload(
        attachment.getOriginalFilename(),
        attachment.getContentType(),
        attachment.getFileSize(),
        content);
  }

  @Transactional
  public void deleteDraftAttachment(
      UUID companyId, UUID reminderId, UUID attachmentId, UUID actorId) {
    ReminderModel reminder =
        reminders
            .findByIdAndCompanyId(reminderId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Reminder not found with ID: " + reminderId));
    if (reminder.getStatus() != ReminderStatus.DRAFT) {
      throw new BusinessRuleException(
          "Anexos só podem ser removidos enquanto o lembrete estiver em rascunho.");
    }
    ReminderAttachmentModel attachment =
        attachments
            .findByIdAndReminderIdAndCompanyId(attachmentId, reminderId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Reminder attachment not found: " + attachmentId));
    attachments.delete(attachment);
    attachmentStorage.delete(companyId, attachment.getStorageKey());
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.REMINDER_ATTACHMENT_DELETED,
        "REMINDER_ATTACHMENT",
        attachmentId);
  }

  @Transactional
  public void applyWhatsAppWebhookStatus(
      String providerMessageId, String rawStatus, String errorMessage) {
    if (providerMessageId == null || providerMessageId.isBlank() || rawStatus == null) {
      return;
    }
    ReminderStatus mapped = mapWebhookStatus(rawStatus);
    if (mapped == null) {
      return;
    }

    ReminderModel reminder = reminders.findByProviderMessageId(providerMessageId).orElse(null);
    if (reminder == null) {
      ReminderAttachmentModel att =
          attachments.findByWhatsappMessageId(providerMessageId).orElse(null);
      if (att != null) {
        reminder = att.getReminder();
      }
    }
    if (reminder == null) {
      return;
    }

    if (shouldTransitionStatus(reminder.getStatus(), mapped)) {
      reminder.setStatus(mapped);
      if (mapped == ReminderStatus.FAILED) {
        reminder.setLastError(
            errorMessage == null || errorMessage.isBlank()
                ? "Entrega rejeitada pelo WhatsApp."
                : errorMessage);
      } else {
        reminder.setLastError(null);
      }
      reminders.save(reminder);
    }

    ReminderDeliveryAttemptModel attempt = new ReminderDeliveryAttemptModel();
    attempt.setCompanyId(reminder.getCompanyId());
    attempt.setReminder(reminder);
    attempt.setAttemptedAt(Instant.now());
    attempt.setStatus(mapped);
    attempt.setProviderMessageId(providerMessageId);
    attempt.setProviderResponse("webhook:" + rawStatus.toLowerCase(Locale.ROOT));
    attempt.setFailureReason(mapped == ReminderStatus.FAILED ? errorMessage : null);
    attempt.setAttemptNumber(Math.max(1, reminder.getAttemptCount()));
    attempts.save(attempt);
  }

  // ---------------------------------------------------------------------------
  // Existing Scheduled / Rule-Based Notifications
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public Page<ReminderResponse> history(UUID companyId, Pageable pageable) {
    return reminders
        .findAllByCompanyIdOrderByScheduledAtDesc(companyId, pageable)
        .map(r -> response(companyId, r));
  }

  @Transactional(readOnly = true)
  public List<ReminderRuleModel> listRules(UUID companyId) {
    return rules.findAllByCompanyIdOrderByEventTypeAscDayOffsetAsc(companyId);
  }

  @Transactional
  public ReminderRuleModel updateRule(UUID companyId, UUID id, ReminderRuleRequest request) {
    ReminderRuleModel rule =
        rules
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder rule not found: " + id));
    rule.setName(request.name().trim());
    rule.setDayOffset(request.dayOffset());
    rule.setEventType(request.eventType());
    rule.setChannel(request.channel());
    rule.setEnabled(request.enabled());
    return rules.save(rule);
  }

  @Transactional
  public int generate(UUID companyId, UUID actor) {
    ZoneId zone = resolveCompanyZone(companyId);
    return generateForCompany(companyId, LocalDate.now(zone), actor);
  }

  private int generateForCompany(UUID companyId, LocalDate today, UUID actor) {
    int created = 0;
    List<AccountReceivableModel> companyReceivables = receivables.findAllByCompanyId(companyId);
    for (ReminderRuleModel rule : rules.findByCompanyIdAndEnabledTrue(companyId)) {
      for (AccountReceivableModel r : companyReceivables) {
        if (!eligible(companyId, r, rule.getChannel())
            || !targetDate(r.getDueDate(), rule).equals(today)) continue;
        String key =
            "RULE:" + companyId + ":" + r.getId() + ":" + rule.getId() + ":" + r.getDueDate();
        if (reminders.findByCompanyIdAndDeduplicationKey(companyId, key).isPresent()) continue;
        ReminderModel reminder = new ReminderModel();
        reminder.setCompanyId(companyId);
        reminder.setCustomer(r.getCustomer());
        reminder.setSale(r.getSale());
        reminder.setReceivable(r);
        reminder.setRule(rule);
        reminder.setChannel(rule.getChannel());
        reminder.setScheduledAt(Instant.now());
        reminder.setStatus(ReminderStatus.PENDING);
        reminder.setDeduplicationKey(key);
        reminder.setCreatedBy(actor);
        reminders.save(reminder);
        created++;
      }
    }
    return created;
  }

  @Transactional
  public ReminderResponse sendManual(UUID companyId, ManualReminderRequest request, UUID actor) {
    AccountReceivableModel r = findReceivable(companyId, request.receivableId());
    ensureEligible(companyId, r, request.channel());
    ZoneId zone = resolveCompanyZone(companyId);
    String key =
        "MANUAL:"
            + companyId
            + ":"
            + r.getId()
            + ":"
            + request.channel()
            + ":"
            + LocalDate.now(zone)
            + ":"
            + (request.message() == null ? "" : request.message().trim());
    ReminderModel reminder =
        reminders
            .findByCompanyIdAndDeduplicationKey(companyId, key)
            .orElseGet(
                () -> {
                  ReminderModel m = new ReminderModel();
                  m.setCompanyId(companyId);
                  m.setCustomer(r.getCustomer());
                  m.setSale(r.getSale());
                  m.setReceivable(r);
                  m.setChannel(request.channel());
                  m.setMessageContent(trimToNull(request.message()));
                  m.setScheduledAt(Instant.now());
                  m.setStatus(ReminderStatus.PENDING);
                  m.setDeduplicationKey(key);
                  m.setCreatedBy(actor);
                  return reminders.save(m);
                });
    deliver(reminder, request.message());
    return response(companyId, reminder);
  }

  @Transactional
  public ReminderResponse retry(UUID companyId, UUID id) {
    ReminderModel r =
        reminders
            .findWithDetailsByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found with ID: " + id));
    if (r.getStatus() != ReminderStatus.FAILED)
      throw new BusinessRuleException("Only failed reminders can be retried safely.");
    if (r.getChannel() == NotificationChannel.WHATSAPP) {
      List<ReminderAttachmentModel> reminderAttachments =
          attachments.findByCompanyIdAndReminderIdOrderByCreatedAtAsc(companyId, id);
      deliverWhatsApp(r, reminderAttachments, null);
      return response(companyId, r, reminderAttachments);
    }
    ensureEligible(companyId, r.getReceivable(), r.getChannel());
    deliver(r, null);
    return response(companyId, r);
  }

  @Scheduled(fixedDelayString = "${app.notifications.poll-interval-ms:60000}")
  @Transactional
  public void processQueue() {
    if (!processingEnabled) return;
    for (CompanyModel company : companies.findAllByActiveTrue()) {
      UUID companyId = company.getId();
      LocalDate today = LocalDate.now(ZoneId.of(company.getTimezone()));
      generateForCompany(companyId, today, null);
      for (ReminderModel reminder :
          reminders.findDueByCompanyId(companyId, Instant.now(), PageRequest.of(0, 20))) {
        if (reminder.getReceivable() != null
            && eligible(companyId, reminder.getReceivable(), reminder.getChannel())) {
          deliver(reminder, null);
        }
      }
    }
  }

  @Transactional
  public PreferenceRequest updatePreferences(
      UUID companyId, UUID customerId, PreferenceRequest request, UUID actor) {
    NotificationPreferenceModel p =
        preferences
            .findByCompanyIdAndCustomerId(companyId, customerId)
            .orElseGet(
                () -> {
                  NotificationPreferenceModel n = new NotificationPreferenceModel();
                  n.setCompanyId(companyId);
                  n.setCustomer(
                      customers
                          .findByIdAndCompanyId(customerId, companyId)
                          .orElseThrow(
                              () ->
                                  new ResourceNotFoundException(
                                      "Customer not found with ID: " + customerId)));
                  return n;
                });
    p.setEmailEnabled(request.emailEnabled());
    p.setWhatsappEnabled(request.whatsappEnabled());
    p.setOptedOut(request.optedOut());
    p.setUpdatedBy(actor);
    p.setUpdatedAt(Instant.now());
    if (request.emailConsent()) p.setEmailConsentAt(Instant.now());
    if (request.whatsappConsent()) p.setWhatsappConsentAt(Instant.now());
    preferences.save(p);
    return request;
  }

  // ---------------------------------------------------------------------------
  // Delivery Implementations
  // ---------------------------------------------------------------------------

  private void deliverWhatsApp(
      ReminderModel reminder, List<ReminderAttachmentModel> reminderAttachments, UUID actorId) {
    reminder.setStatus(ReminderStatus.SENDING);
    reminder.setAttemptCount(reminder.getAttemptCount() + 1);

    try {
      String recipientPhone =
          WhatsAppPhoneNormalizer.normalize(
              reminder.getRecipientPhone(), whatsAppProperties.getDefaultCountryCode());
      reminder.setRecipientPhone(recipientPhone);

      WhatsAppClient.WhatsAppSendResult textResult =
          whatsAppClient.sendTextMessage(recipientPhone, reminder.getMessageContent());
      reminder.setProviderMessageId(textResult.messageId());

      for (ReminderAttachmentModel attachment : reminderAttachments) {
        String mediaId = attachment.getWhatsappMediaId();
        if (mediaId == null || mediaId.isBlank()) {
          byte[] bytes =
              attachmentStorage.load(reminder.getCompanyId(), attachment.getStorageKey());
          WhatsAppClient.WhatsAppMediaUploadResult uploadResult =
              whatsAppClient.uploadMedia(
                  attachment.getOriginalFilename(), attachment.getContentType(), bytes);
          mediaId = uploadResult.mediaId();
          attachment.setWhatsappMediaId(mediaId);
        }
        WhatsAppClient.WhatsAppSendResult mediaResult =
            whatsAppClient.sendMediaMessage(
                recipientPhone,
                mediaId,
                attachment.getContentType(),
                attachment.getOriginalFilename(),
                null);
        attachment.setWhatsappMessageId(mediaResult.messageId());
        attachments.save(attachment);
      }

      reminder.setStatus(ReminderStatus.SENT);
      reminder.setSentAt(Instant.now());
      reminder.setLastError(null);
      reminder.setNextAttemptAt(null);
      recordAttempt(reminder, ReminderStatus.SENT, null, "accepted");
      if (actorId != null) {
        auditService.record(
            reminder.getCompanyId(),
            actorId,
            AccountType.COMPANY,
            AuditAction.REMINDER_SENT,
            "REMINDER",
            reminder.getId());
      }
    } catch (Exception ex) {
      String errorMessage =
          ex.getMessage() == null || ex.getMessage().isBlank()
              ? "Falha ao enviar lembrete pelo WhatsApp."
              : ex.getMessage();
      reminder.setStatus(ReminderStatus.FAILED);
      reminder.setLastError(truncate(errorMessage, 2000));
      reminder.setNextAttemptAt(null);
      recordAttempt(reminder, ReminderStatus.FAILED, reminder.getLastError(), "rejected");
      if (actorId != null) {
        auditService.record(
            reminder.getCompanyId(),
            actorId,
            AccountType.COMPANY,
            AuditAction.REMINDER_FAILED,
            "REMINDER",
            reminder.getId());
      }
    }
    reminders.save(reminder);
  }

  private void deliver(ReminderModel r, String customMessage) {
    r.setStatus(ReminderStatus.SENDING);
    r.setAttemptCount(r.getAttemptCount() + 1);
    try {
      if (r.getChannel() != NotificationChannel.EMAIL)
        throw new BusinessRuleException(
            "WhatsApp reminders remain disabled until Meta account, template, consent and policy requirements are confirmed.");
      if (!emailEnabled)
        throw new BusinessRuleException(
            "Email reminders are disabled; configure app.notifications.email.enabled and SMTP settings.");
      if (mailSender == null)
        throw new BusinessRuleException(
            "Email reminders are enabled but SMTP settings are missing; configure spring.mail.host.");
      String email = r.getCustomer().getEmailGoogleDrive();
      if (email == null || email.isBlank())
        throw new BusinessRuleException("Customer has no notification email.");
      SimpleMailMessage message = new SimpleMailMessage();
      message.setTo(email);
      message.setSubject("Lembrete de pagamento");
      String text =
          customMessage == null || customMessage.isBlank()
              ? "Há uma parcela em aberto com vencimento em " + r.getReceivable().getDueDate() + "."
              : customMessage;
      message.setText(text);
      mailSender.send(message);
      r.setStatus(ReminderStatus.SENT);
      r.setSentAt(Instant.now());
      r.setProviderMessageId("smtp:" + UUID.randomUUID());
      r.setLastError(null);
      recordAttempt(r, ReminderStatus.SENT, null, "accepted");
    } catch (Exception ex) {
      r.setStatus(ReminderStatus.FAILED);
      r.setLastError(truncate(ex.getMessage(), 2000));
      r.setNextAttemptAt(Instant.now().plus(backoff(r.getAttemptCount())));
      recordAttempt(r, ReminderStatus.FAILED, r.getLastError(), "rejected");
    }
    reminders.save(r);
  }

  private void recordAttempt(
      ReminderModel r, ReminderStatus status, String error, String providerResponse) {
    ReminderDeliveryAttemptModel a = new ReminderDeliveryAttemptModel();
    a.setCompanyId(r.getCompanyId());
    a.setReminder(r);
    a.setAttemptedAt(Instant.now());
    a.setStatus(status);
    a.setProviderMessageId(r.getProviderMessageId());
    a.setFailureReason(error);
    a.setProviderResponse(providerResponse);
    a.setAttemptNumber(r.getAttemptCount());
    attempts.save(a);
  }

  // ---------------------------------------------------------------------------
  // Helpers & Validation
  // ---------------------------------------------------------------------------

  static String buildSuggestedMessage(
      String customerName, BigDecimal amount, LocalDate dueDate, String companyName) {
    String safeCustomer =
        customerName == null || customerName.isBlank() ? "Cliente" : customerName.trim();
    String safeCompany =
        companyName == null || companyName.isBlank() ? "Nossa Empresa" : companyName.trim();
    String formattedAmount = formatBrAmount(amount == null ? BigDecimal.ZERO : amount);
    String formattedDate = dueDate == null ? "—" : BR_DATE.format(dueDate);
    return """
        Olá, %s!

        Passando para lembrar que existe um pagamento pendente referente à sua compra.

        Valor pendente: R$ %s
        Vencimento: %s

        Caso já tenha realizado o pagamento, por favor, desconsidere esta mensagem.

        Estamos à disposição!

        %s"""
        .formatted(safeCustomer, formattedAmount, formattedDate, safeCompany);
  }

  private static String formatBrAmount(BigDecimal value) {
    DecimalFormatSymbols symbols = new DecimalFormatSymbols(PT_BR);
    symbols.setGroupingSeparator('.');
    symbols.setDecimalSeparator(',');
    DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
    return format.format(value.setScale(2, RoundingMode.HALF_UP));
  }

  private static String moneyString(BigDecimal value) {
    return value == null ? "0.00" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private static String resolveCompanyName(CompanyModel company) {
    if (company == null) {
      return "Nossa Empresa";
    }
    if (company.getDisplayName() != null && !company.getDisplayName().isBlank()) {
      return company.getDisplayName().trim();
    }
    if (company.getLegalName() != null && !company.getLegalName().isBlank()) {
      return company.getLegalName().trim();
    }
    return "Nossa Empresa";
  }

  private static String validateMessage(String rawMessage) {
    if (rawMessage == null || rawMessage.isBlank()) {
      throw new InvalidRequestException("A mensagem do lembrete é obrigatória.");
    }
    String trimmed = rawMessage.trim();
    if (trimmed.length() > MAX_MESSAGE_LENGTH) {
      throw new InvalidRequestException(
          "A mensagem excede o limite de " + MAX_MESSAGE_LENGTH + " caracteres.");
    }
    return trimmed;
  }

  private List<PreparedAttachment> validateAndPrepareAttachments(List<MultipartFile> files) {
    if (files == null || files.isEmpty()) {
      return List.of();
    }
    List<MultipartFile> nonEmpty = files.stream().filter(Objects::nonNull).toList();
    if (nonEmpty.size() > MAX_ATTACHMENTS_PER_REMINDER) {
      throw new InvalidRequestException(
          "É possível anexar no máximo "
              + MAX_ATTACHMENTS_PER_REMINDER
              + " arquivos por lembrete.");
    }
    long maxSize = attachmentProperties.getMaxSizeBytes();
    List<PreparedAttachment> prepared = new ArrayList<>();
    for (MultipartFile file : nonEmpty) {
      if (file.isEmpty()) {
        throw new InvalidRequestException("Não é permitido enviar arquivos vazios.");
      }
      if (file.getSize() > maxSize) {
        throw new InvalidRequestException(
            "O arquivo excede o tamanho máximo permitido de " + maxSize + " bytes.");
      }
      String contentType = normalizeContentType(file.getContentType());
      Set<String> allowedExtensions = ALLOWED_ATTACHMENT_TYPES.get(contentType);
      if (allowedExtensions == null) {
        throw new InvalidRequestException(
            "Formato de anexo não suportado ("
                + contentType
                + "). Utilize apenas PDF, JPG, JPEG ou PNG.");
      }
      String sanitizedFilename = sanitizeFilename(file.getOriginalFilename());
      String extension = extractExtension(sanitizedFilename);
      if (extension == null || !allowedExtensions.contains(extension)) {
        throw new InvalidRequestException(
            "A extensão do arquivo não corresponde ao tipo " + contentType + ".");
      }
      byte[] content;
      try {
        content = file.getBytes();
      } catch (IOException ex) {
        throw new InvalidRequestException("Não foi possível ler o arquivo enviado.");
      }
      if (content.length == 0 || content.length > maxSize) {
        throw new InvalidRequestException("Tamanho de arquivo inválido.");
      }
      validateFileSignature(contentType, content);
      String storageKey = "rem-" + UUID.randomUUID() + extension;
      prepared.add(new PreparedAttachment(sanitizedFilename, contentType, content, storageKey));
    }
    return prepared;
  }

  private static String normalizeContentType(String contentType) {
    if (contentType == null) {
      return "";
    }
    int semicolon = contentType.indexOf(';');
    String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
    String normalized = base.trim().toLowerCase(Locale.ROOT);
    if ("image/jpg".equals(normalized)) {
      return "image/jpeg";
    }
    return normalized;
  }

  private static String sanitizeFilename(String rawFilename) {
    if (rawFilename == null || rawFilename.isBlank()) {
      throw new InvalidRequestException("O nome do arquivo é obrigatório.");
    }
    String basename = rawFilename.replace('\\', '/');
    int lastSlash = basename.lastIndexOf('/');
    if (lastSlash >= 0) {
      basename = basename.substring(lastSlash + 1);
    }
    String cleaned = basename.replaceAll("[\\p{Cntrl}\"<>|?*:]", "").trim();
    if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..")) {
      throw new InvalidRequestException("Nome de arquivo inválido.");
    }
    return cleaned.length() > 255 ? cleaned.substring(cleaned.length() - 255) : cleaned;
  }

  private static String extractExtension(String filename) {
    int dotIndex = filename.lastIndexOf('.');
    if (dotIndex <= 0 || dotIndex == filename.length() - 1) {
      return null;
    }
    return filename.substring(dotIndex).toLowerCase(Locale.ROOT);
  }

  private static void validateFileSignature(String contentType, byte[] content) {
    boolean valid =
        switch (contentType) {
          case "application/pdf" ->
              content.length >= 5
                  && new String(content, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-");
          case "image/png" ->
              content.length >= 8
                  && (content[0] & 0xFF) == 0x89
                  && content[1] == 0x50
                  && content[2] == 0x4E
                  && content[3] == 0x47
                  && content[4] == 0x0D
                  && content[5] == 0x0A
                  && content[6] == 0x1A
                  && content[7] == 0x0A;
          case "image/jpeg" ->
              content.length >= 3
                  && (content[0] & 0xFF) == 0xFF
                  && (content[1] & 0xFF) == 0xD8
                  && (content[2] & 0xFF) == 0xFF;
          default -> false;
        };
    if (!valid) {
      throw new InvalidRequestException(
          "O conteúdo do arquivo não corresponde ao tipo informado (" + contentType + ").");
    }
  }

  private static ReminderStatus mapWebhookStatus(String rawStatus) {
    return switch (rawStatus.trim().toLowerCase(Locale.ROOT)) {
      case "sent" -> ReminderStatus.SENT;
      case "delivered" -> ReminderStatus.DELIVERED;
      case "read" -> ReminderStatus.READ;
      case "failed" -> ReminderStatus.FAILED;
      default -> null;
    };
  }

  private static boolean shouldTransitionStatus(ReminderStatus current, ReminderStatus next) {
    if (current == next) {
      return false;
    }
    if (next == ReminderStatus.FAILED) {
      return current == ReminderStatus.PENDING
          || current == ReminderStatus.SENDING
          || current == ReminderStatus.SENT;
    }
    return statusRank(next) > statusRank(current);
  }

  private static int statusRank(ReminderStatus status) {
    return switch (status) {
      case DRAFT, PENDING, SENDING -> 0;
      case SENT -> 1;
      case DELIVERED -> 2;
      case READ -> 3;
      case FAILED, CANCELLED -> -1;
    };
  }

  private Duration backoff(int attempt) {
    return Duration.ofMinutes(Math.min(1440L, 15L * (1L << Math.min(6, Math.max(0, attempt - 1)))));
  }

  private ZoneId resolveCompanyZone(UUID companyId) {
    return companies
        .findById(companyId)
        .map(c -> ZoneId.of(c.getTimezone()))
        .orElse(DEFAULT_BUSINESS_ZONE);
  }

  private AccountReceivableModel findReceivable(UUID companyId, UUID id) {
    return receivables
        .findWithSaleAndCustomerByIdAndCompanyId(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Receivable not found with ID: " + id));
  }

  private boolean eligible(UUID companyId, AccountReceivableModel r, NotificationChannel channel) {
    if (r == null) return false;
    if (r.getStatus() != ReceivableStatus.OPEN && r.getStatus() != ReceivableStatus.PARTIALLY_PAID)
      return false;
    if (r.getOutstandingAmount() == null
        || r.getOutstandingAmount().signum() <= 0
        || !r.getCustomer().isActive()) return false;
    NotificationPreferenceModel p =
        preferences.findByCompanyIdAndCustomerId(companyId, r.getCustomer().getId()).orElse(null);
    if (p != null
        && (p.isOptedOut()
            || (channel == NotificationChannel.EMAIL && !p.isEmailEnabled())
            || (channel == NotificationChannel.WHATSAPP && !p.isWhatsappEnabled()))) return false;
    return channel != NotificationChannel.WHATSAPP || p != null && p.getWhatsappConsentAt() != null;
  }

  private void ensureEligible(
      UUID companyId, AccountReceivableModel r, NotificationChannel channel) {
    if (!eligible(companyId, r, channel))
      throw new BusinessRuleException("Receivable is not eligible for this reminder channel.");
  }

  private LocalDate targetDate(LocalDate due, ReminderRuleModel rule) {
    return due.plusDays(rule.getDayOffset());
  }

  private ReminderResponse response(UUID companyId, ReminderModel r) {
    List<ReminderAttachmentModel> reminderAttachments =
        attachments.findByCompanyIdAndReminderIdOrderByCreatedAtAsc(companyId, r.getId());
    return response(companyId, r, reminderAttachments);
  }

  private ReminderResponse response(
      UUID companyId, ReminderModel r, List<ReminderAttachmentModel> reminderAttachments) {
    AccountReceivableModel receivable = r.getReceivable();
    return new ReminderResponse(
        r.getId(),
        r.getSale().getId(),
        receivable != null ? receivable.getId() : null,
        receivable != null ? receivable.getInstallmentNumber() : null,
        receivable != null ? receivable.getInstallmentCount() : null,
        receivable != null ? receivable.getDueDate() : null,
        r.getCustomer().getId(),
        r.getCustomer().getColaborador(),
        r.getRecipientPhone(),
        r.getChannel(),
        r.getStatus(),
        r.getMessageContent(),
        r.getScheduledAt(),
        r.getSentAt(),
        r.getAttemptCount(),
        r.getNextAttemptAt(),
        r.getProviderMessageId(),
        r.getLastError(),
        r.getDeduplicationKey(),
        reminderAttachments.stream().map(ReminderAttachmentResponse::from).toList(),
        attempts.findByCompanyIdAndReminderIdOrderByAttemptedAtDesc(companyId, r.getId()).stream()
            .map(
                a ->
                    new ReminderResponse.DeliveryAttemptResponse(
                        a.getId(),
                        a.getAttemptedAt(),
                        a.getStatus(),
                        a.getAttemptNumber(),
                        a.getProviderMessageId(),
                        a.getProviderResponse(),
                        a.getFailureReason()))
            .toList(),
        r.getCreatedAt(),
        r.getUpdatedAt());
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static String truncate(String value, int maxLen) {
    if (value == null) return null;
    return value.length() > maxLen ? value.substring(0, maxLen) : value;
  }

  private record PreparedAttachment(
      String originalFilename, String contentType, byte[] content, String storageKey) {}
}
