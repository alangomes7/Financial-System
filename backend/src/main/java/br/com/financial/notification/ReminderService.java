package br.com.financial.notification;

import br.com.financial.company.CompanyModel;
import br.com.financial.company.CompanyRepository;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.sale.*;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReminderService {
  private static final ZoneId DEFAULT_BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private final ReminderRepository reminders;
  private final ReminderRuleRepository rules;
  private final ReminderDeliveryAttemptRepository attempts;
  private final NotificationPreferenceRepository preferences;
  private final AccountReceivableRepository receivables;
  private final CustomerRepository customers;
  private final CompanyRepository companies;
  private final JavaMailSender mailSender;
  private final boolean emailEnabled;
  private final boolean processingEnabled;

  public ReminderService(
      ReminderRepository reminders,
      ReminderRuleRepository rules,
      ReminderDeliveryAttemptRepository attempts,
      NotificationPreferenceRepository preferences,
      AccountReceivableRepository receivables,
      CustomerRepository customers,
      CompanyRepository companies,
      ObjectProvider<JavaMailSender> mailSenderProvider,
      @Value("${app.notifications.email.enabled:false}") boolean emailEnabled,
      @Value("${app.notifications.processing-enabled:false}") boolean processingEnabled) {
    this.reminders = reminders;
    this.rules = rules;
    this.attempts = attempts;
    this.preferences = preferences;
    this.receivables = receivables;
    this.customers = customers;
    this.companies = companies;
    this.mailSender = mailSenderProvider.getIfAvailable();
    this.emailEnabled = emailEnabled;
    this.processingEnabled = processingEnabled;
  }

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
                  m.setReceivable(r);
                  m.setChannel(request.channel());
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
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found with ID: " + id));
    ensureEligible(companyId, r.getReceivable(), r.getChannel());
    if (r.getStatus() != ReminderStatus.FAILED)
      throw new BusinessRuleException("Only failed reminders can be retried safely.");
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
        if (eligible(companyId, reminder.getReceivable(), reminder.getChannel())) {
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
      String email = r.getReceivable().getCustomer().getEmailGoogleDrive();
      if (email == null || email.isBlank())
        throw new BusinessRuleException("Customer has no notification email.");
      SimpleMailMessage message = new SimpleMailMessage();
      message.setTo(email);
      message.setSubject("Lembrete de pagamento");
      message.setText(
          customMessage == null || customMessage.isBlank()
              ? "Há uma parcela em aberto com vencimento em " + r.getReceivable().getDueDate() + "."
              : customMessage);
      mailSender.send(message);
      r.setStatus(ReminderStatus.SENT);
      r.setProviderMessageId("smtp:" + UUID.randomUUID());
      r.setLastError(null);
      recordAttempt(r, ReminderStatus.SENT, null);
    } catch (Exception ex) {
      r.setStatus(ReminderStatus.FAILED);
      r.setLastError(ex.getMessage());
      r.setNextAttemptAt(Instant.now().plus(backoff(r.getAttemptCount())));
      recordAttempt(r, ReminderStatus.FAILED, ex.getMessage());
    }
    reminders.save(r);
  }

  private void recordAttempt(ReminderModel r, ReminderStatus status, String error) {
    ReminderDeliveryAttemptModel a = new ReminderDeliveryAttemptModel();
    a.setCompanyId(r.getCompanyId());
    a.setReminder(r);
    a.setAttemptedAt(Instant.now());
    a.setStatus(status);
    a.setProviderMessageId(r.getProviderMessageId());
    a.setFailureReason(error);
    a.setProviderResponse(error == null ? "accepted" : "rejected");
    a.setAttemptNumber(r.getAttemptCount());
    attempts.save(a);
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
    return new ReminderResponse(
        r.getId(),
        r.getReceivable().getId(),
        r.getReceivable().getCustomer().getId(),
        r.getReceivable().getCustomer().getColaborador(),
        r.getChannel(),
        r.getStatus(),
        r.getScheduledAt(),
        r.getAttemptCount(),
        r.getNextAttemptAt(),
        r.getProviderMessageId(),
        r.getLastError(),
        r.getDeduplicationKey(),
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
            .toList());
  }
}
