package br.com.financial.whatsapp.service;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.notification.NotificationPreferenceModel;
import br.com.financial.notification.NotificationPreferenceRepository;
import br.com.financial.notification.WhatsAppPhoneNormalizer;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.dto.WhatsAppCustomerPolicyRequest;
import br.com.financial.whatsapp.dto.WhatsAppCustomerPolicyResponse;
import br.com.financial.whatsapp.entity.WhatsAppTemplateEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import br.com.financial.whatsapp.repository.WhatsAppTemplateRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WhatsAppPolicyService {

  private static final Duration CUSTOMER_SERVICE_WINDOW = Duration.ofHours(24);
  private static final Set<String> OPT_OUT_KEYWORDS =
      Set.of("PARAR", "SAIR", "CANCELAR", "STOP", "UNSUBSCRIBE", "OPTOUT");
  private static final Set<String> OPT_IN_KEYWORDS = Set.of("INICIAR", "START", "RETOMAR");

  private final CustomerRepository customerRepository;
  private final NotificationPreferenceRepository preferenceRepository;
  private final WhatsAppTemplateRepository templateRepository;
  private final WhatsAppProperties properties;
  private final AuditService auditService;
  private final Clock clock;

  @Autowired
  public WhatsAppPolicyService(
      CustomerRepository customerRepository,
      NotificationPreferenceRepository preferenceRepository,
      WhatsAppTemplateRepository templateRepository,
      WhatsAppProperties properties,
      AuditService auditService) {
    this(
        customerRepository,
        preferenceRepository,
        templateRepository,
        properties,
        auditService,
        Clock.systemUTC());
  }

  public WhatsAppPolicyService(
      CustomerRepository customerRepository,
      NotificationPreferenceRepository preferenceRepository,
      WhatsAppTemplateRepository templateRepository,
      WhatsAppProperties properties,
      AuditService auditService,
      Clock clock) {
    this.customerRepository = customerRepository;
    this.preferenceRepository = preferenceRepository;
    this.templateRepository = templateRepository;
    this.properties = properties;
    this.auditService = auditService;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ValidatedRecipient validateAndResolveRecipient(
      UUID companyId,
      UUID customerId,
      boolean isTemplateMessage,
      String templateName,
      String templateLanguage) {
    CustomerModel customer =
        customerRepository
            .findByIdAndCompanyId(customerId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    if (!customer.isActive()) {
      throw new BusinessRuleException("Cannot send WhatsApp messages to an inactive customer.");
    }

    String normalizedPhone =
        WhatsAppPhoneNormalizer.normalize(
            customer.getNumeroContato(), properties.getDefaultCountryCode());

    NotificationPreferenceModel preference =
        preferenceRepository
            .findScopedByCompanyIdAndCustomerId(companyId, customer.getId())
            .orElseThrow(
                () ->
                    new BusinessRuleException(
                        "Customer WhatsApp opt-in consent is required before sending messages."));

    if (preference.isOptedOut()
        || !preference.isWhatsappEnabled()
        || preference.getWhatsappConsentAt() == null) {
      throw new BusinessRuleException("Customer has opted out or has not enabled WhatsApp opt-in.");
    }

    Instant now = clock.instant();
    boolean withinWindow =
        isWithinCustomerServiceWindow(preference.getLastInboundWhatsappAt(), now);

    if (isTemplateMessage) {
      if (templateName == null
          || templateName.isBlank()
          || templateLanguage == null
          || templateLanguage.isBlank()) {
        throw new BusinessRuleException(
            "Template name and language code are required for template messages.");
      }
      WhatsAppTemplateEntity template =
          templateRepository
              .findByCompanyIdAndTemplateNameAndLanguageCode(
                  companyId, templateName.trim(), templateLanguage.trim())
              .orElseThrow(
                  () ->
                      new BusinessRuleException(
                          "WhatsApp template '"
                              + templateName
                              + "' ("
                              + templateLanguage
                              + ") is not registered for this company."));
      if (template.getStatus() != WhatsAppTemplateStatus.APPROVED) {
        throw new BusinessRuleException(
            "WhatsApp template '"
                + templateName
                + "' is "
                + template.getStatus()
                + " and cannot be sent until APPROVED by Meta.");
      }
    } else if (!withinWindow) {
      throw new BusinessRuleException(
          "Outside the 24-hour customer service window. Use an approved Meta message template or wait for an inbound customer message.");
    }

    return new ValidatedRecipient(customer, normalizedPhone, withinWindow);
  }

  @Transactional(readOnly = true)
  public WhatsAppCustomerPolicyResponse getCustomerPolicy(UUID companyId, UUID customerId) {
    CustomerModel customer =
        customerRepository
            .findByIdAndCompanyId(customerId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    NotificationPreferenceModel pref =
        preferenceRepository.findScopedByCompanyIdAndCustomerId(companyId, customerId).orElse(null);
    return toPolicyResponse(customer, pref, clock.instant());
  }

  @Transactional
  public WhatsAppCustomerPolicyResponse updateCustomerPolicy(
      UUID companyId, UUID customerId, UUID actorId, WhatsAppCustomerPolicyRequest request) {
    CustomerModel customer =
        customerRepository
            .findByIdAndCompanyId(customerId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    Instant now = clock.instant();
    NotificationPreferenceModel pref =
        preferenceRepository
            .findScopedByCompanyIdAndCustomerId(companyId, customerId)
            .orElseGet(
                () -> {
                  NotificationPreferenceModel created = new NotificationPreferenceModel();
                  created.setCompanyId(companyId);
                  created.setCustomer(customer);
                  created.setEmailEnabled(true);
                  return created;
                });

    boolean optedOut = request.optedOut();
    boolean whatsappEnabled = !optedOut && request.whatsappEnabled();
    pref.setOptedOut(optedOut);
    pref.setWhatsappEnabled(whatsappEnabled);
    if (whatsappEnabled && pref.getWhatsappConsentAt() == null) {
      pref.setWhatsappConsentAt(now);
    }
    if (optedOut) {
      pref.setWhatsappOptOutAt(now);
    } else {
      pref.setWhatsappOptOutAt(null);
    }
    pref.setUpdatedBy(actorId);
    pref.setUpdatedAt(now);

    NotificationPreferenceModel saved = preferenceRepository.save(pref);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.WHATSAPP_CUSTOMER_POLICY_UPDATED,
        "CUSTOMER_WHATSAPP_POLICY",
        customerId);
    return toPolicyResponse(customer, saved, now);
  }

  @Transactional
  public void recordInboundMessage(
      UUID companyId, String senderPhoneRaw, String textBody, Instant occurredAt) {
    if (companyId == null || senderPhoneRaw == null || senderPhoneRaw.isBlank()) {
      return;
    }
    String normalizedInbound =
        WhatsAppPhoneNormalizer.tryNormalize(senderPhoneRaw, properties.getDefaultCountryCode());
    if (normalizedInbound == null) {
      return;
    }
    Instant effectiveTime = occurredAt != null ? occurredAt : clock.instant();
    String normalizedText = textBody == null ? "" : textBody.trim().toUpperCase(Locale.ROOT);

    List<CustomerModel> companyCustomers =
        customerRepository
            .searchCustomers(
                companyId, null, true, org.springframework.data.domain.Pageable.unpaged())
            .getContent();

    for (CustomerModel customer : companyCustomers) {
      String customerNormalized =
          WhatsAppPhoneNormalizer.tryNormalize(
              customer.getNumeroContato(), properties.getDefaultCountryCode());
      if (!normalizedInbound.equals(customerNormalized)) {
        continue;
      }
      NotificationPreferenceModel pref =
          preferenceRepository
              .findScopedByCompanyIdAndCustomerId(companyId, customer.getId())
              .orElseGet(
                  () -> {
                    NotificationPreferenceModel created = new NotificationPreferenceModel();
                    created.setCompanyId(companyId);
                    created.setCustomer(customer);
                    created.setEmailEnabled(true);
                    return created;
                  });
      if (pref.getLastInboundWhatsappAt() == null
          || effectiveTime.isAfter(pref.getLastInboundWhatsappAt())) {
        pref.setLastInboundWhatsappAt(effectiveTime);
      }
      if (OPT_OUT_KEYWORDS.contains(normalizedText)) {
        pref.setOptedOut(true);
        pref.setWhatsappEnabled(false);
        pref.setWhatsappOptOutAt(effectiveTime);
      } else if (OPT_IN_KEYWORDS.contains(normalizedText)) {
        pref.setOptedOut(false);
        pref.setWhatsappEnabled(true);
        if (pref.getWhatsappConsentAt() == null) {
          pref.setWhatsappConsentAt(effectiveTime);
        }
        pref.setWhatsappOptOutAt(null);
      }
      pref.setUpdatedAt(clock.instant());
      preferenceRepository.save(pref);
    }
  }

  private WhatsAppCustomerPolicyResponse toPolicyResponse(
      CustomerModel customer, NotificationPreferenceModel pref, Instant now) {
    String normalizedPhone =
        WhatsAppPhoneNormalizer.tryNormalize(
            customer.getNumeroContato(), properties.getDefaultCountryCode());
    Instant lastInbound = pref != null ? pref.getLastInboundWhatsappAt() : null;
    boolean withinWindow = isWithinCustomerServiceWindow(lastInbound, now);
    Instant expiresAt = lastInbound != null ? lastInbound.plus(CUSTOMER_SERVICE_WINDOW) : null;

    return new WhatsAppCustomerPolicyResponse(
        customer.getId(),
        customer.getColaborador(),
        customer.getNumeroContato(),
        normalizedPhone,
        pref != null && pref.isWhatsappEnabled(),
        pref != null && pref.isOptedOut(),
        pref != null ? pref.getWhatsappConsentAt() : null,
        pref != null ? pref.getWhatsappOptOutAt() : null,
        lastInbound,
        withinWindow,
        expiresAt);
  }

  public static boolean isWithinCustomerServiceWindow(Instant lastInboundAt, Instant now) {
    if (lastInboundAt == null || now == null) {
      return false;
    }
    Instant cutoff = now.minus(CUSTOMER_SERVICE_WINDOW);
    return !lastInboundAt.isBefore(cutoff);
  }

  public record ValidatedRecipient(
      CustomerModel customer, String normalizedPhone, boolean withinCustomerServiceWindow) {}
}
