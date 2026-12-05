package br.com.financial.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.company.CompanyModel;
import br.com.financial.company.CompanyRepository;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.expense.AttachmentProperties;
import br.com.financial.expense.AttachmentStorage;
import br.com.financial.sale.AccountReceivableModel;
import br.com.financial.sale.AccountReceivableRepository;
import br.com.financial.sale.ReceivableStatus;
import br.com.financial.sale.SaleModel;
import br.com.financial.sale.SaleRepository;
import br.com.financial.sale.SaleStatus;
import br.com.financial.shared.exceptions.InvalidRequestException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ReminderServiceTest {

  private ReminderRepository reminderRepository;
  private ReminderRuleRepository ruleRepository;
  private ReminderDeliveryAttemptRepository attemptRepository;
  private ReminderAttachmentRepository attachmentRepository;
  private NotificationPreferenceRepository preferenceRepository;
  private SaleRepository saleRepository;
  private AccountReceivableRepository receivableRepository;
  private CustomerRepository customerRepository;
  private CompanyRepository companyRepository;
  private AttachmentStorage attachmentStorage;
  private AttachmentProperties attachmentProperties;
  private WhatsAppClient whatsAppClient;
  private WhatsAppProperties whatsAppProperties;
  private AuditService auditService;
  private ReminderService service;

  private UUID companyId;
  private UUID actorId;
  private UUID customerId;
  private UUID saleId;
  private UUID receivableId;
  private CompanyModel company;
  private CustomerModel customer;
  private SaleModel sale;
  private AccountReceivableModel receivable;

  @BeforeEach
  void setUp() throws Exception {
    reminderRepository = mock(ReminderRepository.class);
    ruleRepository = mock(ReminderRuleRepository.class);
    attemptRepository = mock(ReminderDeliveryAttemptRepository.class);
    attachmentRepository = mock(ReminderAttachmentRepository.class);
    preferenceRepository = mock(NotificationPreferenceRepository.class);
    saleRepository = mock(SaleRepository.class);
    receivableRepository = mock(AccountReceivableRepository.class);
    customerRepository = mock(CustomerRepository.class);
    companyRepository = mock(CompanyRepository.class);
    attachmentStorage = mock(AttachmentStorage.class);
    attachmentProperties = new AttachmentProperties();
    whatsAppClient = mock(WhatsAppClient.class);
    whatsAppProperties = new WhatsAppProperties();
    auditService = mock(AuditService.class);

    service =
        new ReminderService(
            reminderRepository,
            ruleRepository,
            attemptRepository,
            attachmentRepository,
            preferenceRepository,
            saleRepository,
            receivableRepository,
            customerRepository,
            companyRepository,
            attachmentStorage,
            attachmentProperties,
            whatsAppClient,
            whatsAppProperties,
            auditService,
            (org.springframework.mail.javamail.JavaMailSender) null,
            false,
            false);

    companyId = UUID.randomUUID();
    actorId = UUID.randomUUID();
    customerId = UUID.randomUUID();
    saleId = UUID.randomUUID();
    receivableId = UUID.randomUUID();

    company = new CompanyModel();
    company.setId(companyId);
    company.setDisplayName("Alpha Aviário");
    company.setLegalName("Alpha Aviário Ltda.");
    company.setTimezone("America/Sao_Paulo");

    customer = new CustomerModel();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setColaborador("Maria Silva");
    customer.setNumeroContato("(11) 99876-5432");
    customer.setActive(true);

    sale = new SaleModel();
    setField(sale, "id", saleId);
    sale.setCompanyId(companyId);
    sale.setCustomer(customer);
    sale.setSaleDate(LocalDate.of(2026, 12, 1));
    sale.setStatus(SaleStatus.PARTIALLY_PAID);
    sale.setTotalAmount(new BigDecimal("1500.00"));

    receivable = new AccountReceivableModel();
    setField(receivable, "id", receivableId);
    receivable.setCompanyId(companyId);
    receivable.setSale(sale);
    receivable.setCustomer(customer);
    receivable.setInstallmentNumber(2);
    receivable.setInstallmentCount(3);
    receivable.setOriginalAmount(new BigDecimal("500.00"));
    receivable.setAllocatedAmount(new BigDecimal("150.00"));
    receivable.setOutstandingAmount(new BigDecimal("350.00"));
    receivable.setDueDate(LocalDate.of(2026, 12, 20));
    receivable.setStatus(ReceivableStatus.PARTIALLY_PAID);

    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(saleRepository.findWithCustomerByIdAndCompanyId(saleId, companyId))
        .thenReturn(Optional.of(sale));
    when(receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, saleId))
        .thenReturn(List.of(receivable));
    when(receivableRepository.findWithSaleAndCustomerByIdAndCompanyId(receivableId, companyId))
        .thenReturn(Optional.of(receivable));
    when(reminderRepository.save(any(ReminderModel.class)))
        .thenAnswer(
            inv -> {
              ReminderModel m = inv.getArgument(0);
              if (m.getId() == null) {
                setField(m, "id", UUID.randomUUID());
              }
              return m;
            });
    when(attachmentRepository.save(any(ReminderAttachmentModel.class)))
        .thenAnswer(
            inv -> {
              ReminderAttachmentModel a = inv.getArgument(0);
              if (a.getId() == null) {
                setField(a, "id", UUID.randomUUID());
              }
              return a;
            });
  }

  @Test
  void composeContextFormatsSuggestedMessageWithBrazilianCurrencyAndDate() {
    when(whatsAppClient.isConfigured()).thenReturn(true);

    ReminderComposeContextResponse context =
        service.composeContext(companyId, saleId, receivableId);

    assertThat(context.customerName()).isEqualTo("Maria Silva");
    assertThat(context.normalizedWhatsAppPhone()).isEqualTo("5511998765432");
    assertThat(context.saleTotalAmount()).isEqualTo("1500.00");
    assertThat(context.saleAllocatedAmount()).isEqualTo("150.00");
    assertThat(context.saleOutstandingAmount()).isEqualTo("350.00");
    assertThat(context.installmentOutstandingAmount()).isEqualTo("350.00");
    assertThat(context.suggestedMessage())
        .contains("Olá, Maria Silva!")
        .contains("Valor pendente: R$ 350,00")
        .contains("Vencimento: 20/12/2026")
        .contains("Alpha Aviário");
  }

  @Test
  void sendWhatsAppReminderWithAttachmentsPersistsSentStatusAndMediaIdsWithoutTouchingPayments() {
    when(whatsAppClient.isConfigured()).thenReturn(true);
    when(whatsAppClient.sendTextMessage(eq("5511998765432"), anyString()))
        .thenReturn(new WhatsAppClient.WhatsAppSendResult("wamid.text.1", "{}"));
    when(whatsAppClient.uploadMedia(anyString(), anyString(), any()))
        .thenReturn(new WhatsAppClient.WhatsAppMediaUploadResult("media-1", "{}"))
        .thenReturn(new WhatsAppClient.WhatsAppMediaUploadResult("media-2", "{}"));
    when(whatsAppClient.sendMediaMessage(
            eq("5511998765432"), eq("media-1"), eq("application/pdf"), eq("fatura.pdf"), eq(null)))
        .thenReturn(new WhatsAppClient.WhatsAppSendResult("wamid.doc.1", "{}"));
    when(whatsAppClient.sendMediaMessage(
            eq("5511998765432"), eq("media-2"), eq("image/png"), eq("comprovante.png"), eq(null)))
        .thenReturn(new WhatsAppClient.WhatsAppSendResult("wamid.img.2", "{}"));

    byte[] pdfBytes = "%PDF-1.7\nfatura".getBytes(StandardCharsets.US_ASCII);
    byte[] pngBytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01};
    MockMultipartFile pdf =
        new MockMultipartFile("files", "fatura.pdf", "application/pdf", pdfBytes);
    MockMultipartFile png =
        new MockMultipartFile("files", "comprovante.png", "image/png", pngBytes);

    ReminderResponse response =
        service.createAndOptionallySendWhatsAppReminder(
            companyId,
            saleId,
            receivableId,
            "Olá, Maria Silva! Pagamento pendente.",
            true,
            List.of(pdf, png),
            actorId);

    assertThat(response.status()).isEqualTo(ReminderStatus.SENT);
    assertThat(response.recipientPhone()).isEqualTo("5511998765432");
    assertThat(response.providerMessageId()).isEqualTo("wamid.text.1");
    assertThat(response.sentAt()).isNotNull();
    assertThat(response.attachments()).hasSize(2);
    assertThat(response.attachments().get(0).whatsappMediaId()).isEqualTo("media-1");
    assertThat(response.attachments().get(0).whatsappMessageId()).isEqualTo("wamid.doc.1");
    assertThat(response.attachments().get(1).whatsappMessageId()).isEqualTo("wamid.img.2");

    verify(attachmentStorage, org.mockito.Mockito.times(2))
        .store(eq(companyId), anyString(), any());
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            any(),
            eq(AuditAction.REMINDER_SENT),
            eq("REMINDER"),
            any());
    assertThat(receivable.getAllocatedAmount()).isEqualByComparingTo("150.00");
    assertThat(receivable.getOutstandingAmount()).isEqualByComparingTo("350.00");
  }

  @Test
  void sendWhatsAppReminderWhenUnconfiguredRecordsFailedAndNeverSimulatesSent() {
    when(whatsAppClient.sendTextMessage(anyString(), anyString()))
        .thenThrow(
            new WhatsAppClient.WhatsAppNotConfiguredException(
                "Integração WhatsApp Business Cloud API não configurada."));

    ReminderResponse response =
        service.createAndOptionallySendWhatsAppReminder(
            companyId, saleId, null, "Lembrete pendente", true, List.of(), actorId);

    assertThat(response.status()).isEqualTo(ReminderStatus.FAILED);
    assertThat(response.lastError()).contains("não configurada");
    assertThat(response.sentAt()).isNull();
    assertThat(response.providerMessageId()).isNull();
    verify(attemptRepository).save(any(ReminderDeliveryAttemptModel.class));
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            any(),
            eq(AuditAction.REMINDER_FAILED),
            eq("REMINDER"),
            any());
  }

  @Test
  void saveDraftDoesNotCallWhatsAppAndAllowsDeletingAttachmentBeforeSending() throws Exception {
    byte[] jpegBytes = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
    MockMultipartFile jpg = new MockMultipartFile("files", "boleto.jpg", "image/jpeg", jpegBytes);

    ReminderResponse draft =
        service.createAndOptionallySendWhatsAppReminder(
            companyId, saleId, null, "Rascunho de cobrança", false, List.of(jpg), actorId);

    assertThat(draft.status()).isEqualTo(ReminderStatus.DRAFT);
    assertThat(draft.attachments()).hasSize(1);
    verify(whatsAppClient, never()).sendTextMessage(anyString(), anyString());

    UUID reminderId = draft.id();
    UUID attId = draft.attachments().getFirst().id();
    ReminderModel draftModel = new ReminderModel();
    setField(draftModel, "id", reminderId);
    draftModel.setCompanyId(companyId);
    draftModel.setStatus(ReminderStatus.DRAFT);
    ReminderAttachmentModel attModel = new ReminderAttachmentModel();
    attModel.setId(attId);
    attModel.setCompanyId(companyId);
    attModel.setReminder(draftModel);
    attModel.setStorageKey("rem-test.jpg");

    when(reminderRepository.findByIdAndCompanyId(reminderId, companyId))
        .thenReturn(Optional.of(draftModel));
    when(attachmentRepository.findByIdAndReminderIdAndCompanyId(attId, reminderId, companyId))
        .thenReturn(Optional.of(attModel));

    service.deleteDraftAttachment(companyId, reminderId, attId, actorId);

    verify(attachmentRepository).delete(attModel);
    verify(attachmentStorage).delete(companyId, "rem-test.jpg");
  }

  @Test
  void rejectsInvalidAttachmentSignature() {
    MockMultipartFile fakePdf =
        new MockMultipartFile(
            "files",
            "malicious.pdf",
            "application/pdf",
            "not-a-real-pdf".getBytes(StandardCharsets.UTF_8));

    assertThatThrownBy(
            () ->
                service.createAndOptionallySendWhatsAppReminder(
                    companyId, saleId, null, "Mensagem", true, List.of(fakePdf), actorId))
        .isInstanceOf(InvalidRequestException.class)
        .hasMessageContaining("não corresponde ao tipo informado");
  }

  @Test
  void webhookTransitionsStatusesMonotonically() throws Exception {
    ReminderModel reminder = new ReminderModel();
    setField(reminder, "id", UUID.randomUUID());
    reminder.setCompanyId(companyId);
    reminder.setCustomer(customer);
    reminder.setSale(sale);
    reminder.setStatus(ReminderStatus.SENT);
    reminder.setProviderMessageId("wamid.123");
    reminder.setAttemptCount(1);

    when(reminderRepository.findByProviderMessageId("wamid.123")).thenReturn(Optional.of(reminder));

    service.applyWhatsAppWebhookStatus("wamid.123", "delivered", null);
    assertThat(reminder.getStatus()).isEqualTo(ReminderStatus.DELIVERED);

    service.applyWhatsAppWebhookStatus("wamid.123", "read", null);
    assertThat(reminder.getStatus()).isEqualTo(ReminderStatus.READ);

    // Out-of-order delivered event must not downgrade READ back to DELIVERED
    service.applyWhatsAppWebhookStatus("wamid.123", "delivered", null);
    assertThat(reminder.getStatus()).isEqualTo(ReminderStatus.READ);
  }

  @Test
  void normalizesBrazilianPhoneNumbers() {
    assertThat(WhatsAppPhoneNormalizer.normalize("(11) 99999-1234", "55"))
        .isEqualTo("5511999991234");
    assertThat(WhatsAppPhoneNormalizer.normalize("+55 11 99999-1234", "55"))
        .isEqualTo("5511999991234");
    assertThatThrownBy(() -> WhatsAppPhoneNormalizer.normalize("123", "55"))
        .isInstanceOf(InvalidRequestException.class);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(name);
    f.setAccessible(true);
    f.set(target, value);
  }
}
