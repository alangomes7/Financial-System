package br.com.financial.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.notification.NotificationPreferenceModel;
import br.com.financial.notification.NotificationPreferenceRepository;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppTemplateEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import br.com.financial.whatsapp.repository.WhatsAppTemplateRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

class WhatsAppPolicyServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-04T15:00:00Z");

  private final CustomerRepository customerRepository = mock(CustomerRepository.class);
  private final NotificationPreferenceRepository preferenceRepository =
      mock(NotificationPreferenceRepository.class);
  private final WhatsAppTemplateRepository templateRepository =
      mock(WhatsAppTemplateRepository.class);
  private final WhatsAppProperties properties = new WhatsAppProperties();
  private final AuditService auditService = mock(AuditService.class);
  private final WhatsAppPolicyService policyService =
      new WhatsAppPolicyService(
          customerRepository,
          preferenceRepository,
          templateRepository,
          properties,
          auditService,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void blocksFreeFormOutside24hWindowButAllowsApprovedTemplate() {
    UUID companyId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();

    CustomerModel customer = new CustomerModel();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setColaborador("Maria");
    customer.setNumeroContato("(11) 99999-1234");
    customer.setActive(true);

    NotificationPreferenceModel pref = new NotificationPreferenceModel();
    pref.setCompanyId(companyId);
    pref.setCustomer(customer);
    pref.setWhatsappEnabled(true);
    pref.setOptedOut(false);
    pref.setWhatsappConsentAt(NOW.minusSeconds(3600));
    pref.setLastInboundWhatsappAt(NOW.minusSeconds(25 * 3600));

    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.of(customer));
    when(preferenceRepository.findScopedByCompanyIdAndCustomerId(companyId, customerId))
        .thenReturn(Optional.of(pref));

    assertThatThrownBy(
            () ->
                policyService.validateAndResolveRecipient(companyId, customerId, false, null, null))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("24-hour");

    WhatsAppTemplateEntity pendingTemplate = new WhatsAppTemplateEntity();
    pendingTemplate.setStatus(WhatsAppTemplateStatus.PENDING);
    when(templateRepository.findByCompanyIdAndTemplateNameAndLanguageCode(
            companyId, "payment_reminder", "pt_BR"))
        .thenReturn(Optional.of(pendingTemplate));

    assertThatThrownBy(
            () ->
                policyService.validateAndResolveRecipient(
                    companyId, customerId, true, "payment_reminder", "pt_BR"))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("PENDING");

    pendingTemplate.setStatus(WhatsAppTemplateStatus.APPROVED);
    var recipient =
        policyService.validateAndResolveRecipient(
            companyId, customerId, true, "payment_reminder", "pt_BR");
    assertThat(recipient.normalizedPhone()).isEqualTo("5511999991234");
    assertThat(recipient.withinCustomerServiceWindow()).isFalse();
  }

  @Test
  void inboundOptOutKeywordMarksCustomerOptedOut() {
    UUID companyId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();

    CustomerModel customer = new CustomerModel();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setNumeroContato("11988887777");
    customer.setActive(true);

    NotificationPreferenceModel pref = new NotificationPreferenceModel();
    pref.setCompanyId(companyId);
    pref.setCustomer(customer);
    pref.setWhatsappEnabled(true);
    pref.setWhatsappConsentAt(NOW.minusSeconds(1000));

    when(customerRepository.searchCustomers(eq(companyId), any(), eq(true), any()))
        .thenReturn(new PageImpl<>(List.of(customer)));
    when(preferenceRepository.findScopedByCompanyIdAndCustomerId(companyId, customerId))
        .thenReturn(Optional.of(pref));

    policyService.recordInboundMessage(companyId, "5511988887777", "  parar ", NOW);

    assertThat(pref.isOptedOut()).isTrue();
    assertThat(pref.isWhatsappEnabled()).isFalse();
    assertThat(pref.getWhatsappOptOutAt()).isEqualTo(NOW);
    assertThat(pref.getLastInboundWhatsappAt()).isEqualTo(NOW);
    verify(preferenceRepository).save(pref);
  }

  @Test
  void updateCustomerPolicyRecordsConsentAndAudit() {
    UUID companyId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();

    CustomerModel customer = new CustomerModel();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setColaborador("Joao");
    customer.setNumeroContato("11977776666");

    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.of(customer));
    when(preferenceRepository.findScopedByCompanyIdAndCustomerId(companyId, customerId))
        .thenReturn(Optional.empty());
    when(preferenceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    var result =
        policyService.updateCustomerPolicy(
            companyId,
            customerId,
            actorId,
            new br.com.financial.whatsapp.dto.WhatsAppCustomerPolicyRequest(true, false));

    assertThat(result.whatsappEnabled()).isTrue();
    assertThat(result.optedOut()).isFalse();
    assertThat(result.whatsappConsentAt()).isEqualTo(NOW);
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            any(),
            eq(AuditAction.WHATSAPP_CUSTOMER_POLICY_UPDATED),
            eq("CUSTOMER_WHATSAPP_POLICY"),
            eq(customerId));
  }
}
