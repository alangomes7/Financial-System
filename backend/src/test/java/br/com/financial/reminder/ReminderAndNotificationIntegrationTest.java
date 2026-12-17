package br.com.financial.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.notification.provider.MockNotificationProvider.MockBehavior;
import br.com.financial.notification.service.NotificationService;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.MarkReminderSentRequest;
import br.com.financial.reminder.dto.ReminderAttachmentRequest;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.dto.UpdateReminderRequest;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderDelivery;
import br.com.financial.reminder.service.ReminderScheduler;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class ReminderAndNotificationIntegrationTest extends AbstractIntegrationTest {

  @Autowired private ReminderScheduler reminderScheduler;
  @Autowired private NotificationService notificationService;
  @Autowired private Clock clock;

  @Test
  void shouldSupportReminderCrudAttachmentsMockDeliveryRetriesSchedulingAutoGenerationAndIsolation()
      throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Company Alpha",
        "alpha@company.com",
        "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Company Beta",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System Admin forbidden from reminders and settings
    mockMvc
        .perform(
            get("/api/reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    CustomerResponse alice =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Alice", "+5511999991111");
    ProductResponse service =
        createProduct(alphaTokens.accessToken(), "Subscription", 10, new BigDecimal("200.00"));

    LocalDate companyToday = LocalDate.now(clock.withZone(ZoneId.of("America/Sao_Paulo")));
    SaleResponse sale =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            service.id(),
            2,
            companyToday.plusDays(1),
            companyToday.plusDays(2));
    UUID paidInstId = sale.installments().get(0).id();
    UUID upcomingInstId = sale.installments().get(1).id();

    // Pay installment #1 in full so automatic reminders skip it
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", paidInstId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("100.00"), PaymentMethod.PIX, null, null, null))))
        .andExpect(status().isCreated());

    // Unsupported attachment MIME type rejected -> 400
    mockMvc
        .perform(
            post("/api/reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReminderRequest(
                            alice.id(),
                            upcomingInstId,
                            NotificationChannel.WHATSAPP,
                            "Please see attachment",
                            null,
                            List.of(
                                new ReminderAttachmentRequest(
                                    "script.exe",
                                    "https://cdn.example.com/script.exe",
                                    "application/octet-stream",
                                    100L)),
                            false))))
        .andExpect(status().isBadRequest());

    // Create manual reminder with PDF + PNG attachments, update while PENDING, then send immediately
    MvcResult createManualResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                alice.id(),
                                upcomingInstId,
                                NotificationChannel.WHATSAPP,
                                "Initial draft message",
                                null,
                                List.of(
                                    new ReminderAttachmentRequest(
                                        "invoice.pdf",
                                        "https://cdn.example.com/invoice.pdf",
                                        "application/pdf",
                                        2048L)),
                                false))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.attachments.length()").value(1))
            .andReturn();
    ReminderResponse manualReminder =
        objectMapper.readValue(
            createManualResult.getResponse().getContentAsString(), ReminderResponse.class);

    mockMvc
        .perform(
            put("/api/reminders/{id}", manualReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReminderRequest(
                            "Updated reminder message",
                            null,
                            List.of(
                                new ReminderAttachmentRequest(
                                    "invoice.pdf",
                                    "https://cdn.example.com/invoice.pdf",
                                    "application/pdf",
                                    2048L),
                                new ReminderAttachmentRequest(
                                    "qr.png",
                                    "https://cdn.example.com/qr.png",
                                    "image/png",
                                    1024L))))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Updated reminder message"))
        .andExpect(jsonPath("$.attachments.length()").value(2));

    // Send manually via MockNotificationProvider -> SENT + delivery recorded
    mockMvc
        .perform(
            post("/api/reminders/{id}/send", manualReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SENT"))
        .andExpect(jsonPath("$.sentAt").isNotEmpty())
        .andExpect(jsonPath("$.externalMessageId").isNotEmpty())
        .andExpect(jsonPath("$.deliveries.length()").value(1))
        .andExpect(jsonPath("$.deliveries[0].providerName").value("MOCK"))
        .andExpect(jsonPath("$.deliveries[0].status").value("SENT"));

    // Updating or re-sending a SENT reminder -> 409 Conflict
    mockMvc
        .perform(
            post("/api/reminders/{id}/send", manualReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isConflict());

    // Scheduled reminder in future is NOT sent by scheduler; cancelled reminder is NOT sent
    Instant futureTime = Instant.now(clock).plusSeconds(3600);
    MvcResult scheduledResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                alice.id(),
                                upcomingInstId,
                                NotificationChannel.WHATSAPP,
                                "Future reminder",
                                futureTime,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    ReminderResponse scheduledReminder =
        objectMapper.readValue(
            scheduledResult.getResponse().getContentAsString(), ReminderResponse.class);

    assertThat(reminderScheduler.processDueAndRetryableReminders()).isZero();

    mockMvc
        .perform(
            post("/api/reminders/{id}/cancel", scheduledReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"))
        .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

    mockMvc
        .perform(
            post("/api/reminders/{id}/send", scheduledReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isConflict());

    // Temporary failure + scheduler retry flow
    mockNotificationProvider.setBehavior(MockBehavior.TEMPORARY_FAILURE);
    MvcResult retryableResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                alice.id(),
                                upcomingInstId,
                                NotificationChannel.WHATSAPP,
                                "Retry me",
                                null,
                                null,
                                true))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("FAILED"))
            .andExpect(jsonPath("$.retryCount").value(1))
            .andExpect(jsonPath("$.nextRetryAt").isNotEmpty())
            .andExpect(jsonPath("$.deliveries[0].retryable").value(true))
            .andReturn();
    ReminderResponse retryableReminder =
        objectMapper.readValue(
            retryableResult.getResponse().getContentAsString(), ReminderResponse.class);

    // Move next_retry_at into the past so scheduler picks it up, switch provider back to SUCCESS
    Reminder retryEntity = reminderRepository.findById(retryableReminder.id()).orElseThrow();
    retryEntity.setNextRetryAt(Instant.now(clock).minusSeconds(5));
    reminderRepository.save(retryEntity);
    mockNotificationProvider.setBehavior(MockBehavior.SUCCESS);

    assertThat(reminderScheduler.processDueAndRetryableReminders()).isEqualTo(1);

    mockMvc
        .perform(
            get("/api/reminders/{id}/deliveries", retryableReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].attemptNumber").value(2))
        .andExpect(jsonPath("$[0].status").value("SENT"))
        .andExpect(jsonPath("$[1].attemptNumber").value(1))
        .andExpect(jsonPath("$[1].status").value("FAILED"));

    // Permanent failure sets nextRetryAt = null and cannot be retried
    mockNotificationProvider.setBehavior(MockBehavior.PERMANENT_FAILURE);
    MvcResult permResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                alice.id(),
                                null,
                                NotificationChannel.WHATSAPP,
                                "Permanent fail",
                                null,
                                null,
                                true))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("FAILED"))
            .andExpect(jsonPath("$.nextRetryAt").isEmpty())
            .andReturn();
    ReminderResponse permReminder =
        objectMapper.readValue(permResult.getResponse().getContentAsString(), ReminderResponse.class);
    mockNotificationProvider.reset();

    assertThat(reminderScheduler.processDueAndRetryableReminders()).isZero();
    mockMvc
        .perform(
            post("/api/reminders/{id}/send", permReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isConflict());

    // Automatic reminder settings & idempotent generation (skips paid installment #1, generates only for #2)
    mockMvc
        .perform(
            put("/api/settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanySettingsRequest(
                            true, 3, 3, 3, 2, "America/Sao_Paulo"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.automaticRemindersEnabled").value(true))
        .andExpect(jsonPath("$.timezone").value("America/Sao_Paulo"));

    mockMvc
        .perform(
            post("/api/reminders/generate-automatic")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.generatedCount").value(1));

    // Duplicate scheduler execution generates 0 additional reminders
    assertThat(reminderScheduler.generateAutomaticRemindersForAllEnabledCompanies()).isZero();

    mockMvc
        .perform(
            get("/api/reminders")
                .param("triggerType", "AUTOMATIC")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].installmentId").value(upcomingInstId.toString()))
        .andExpect(jsonPath("$[0].status").value("PENDING"));

    // Tenant isolation: Company Beta cannot view, send, or cancel Company A reminders
    mockMvc
        .perform(
            get("/api/reminders/{id}", manualReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            post("/api/reminders/{id}/cancel", manualReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            post("/api/reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReminderRequest(
                            alice.id(),
                            null,
                            NotificationChannel.WHATSAPP,
                            "Cross-tenant",
                            null,
                            null,
                            false))))
        .andExpect(status().isNotFound());
  }

  @Test
  void shouldPreventDuplicateNotificationProcessingUnderConcurrency() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");
    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Company Alpha",
        "alpha@company.com",
        "alpha@login.com");
    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");

    CustomerResponse alice =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Alice", "+5511999991111");

    MvcResult createResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                alice.id(),
                                null,
                                NotificationChannel.WHATSAPP,
                                "Concurrent test",
                                null,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    ReminderResponse reminder =
        objectMapper.readValue(createResult.getResponse().getContentAsString(), ReminderResponse.class);

    CountDownLatch readyLatch = new CountDownLatch(2);
    CountDownLatch startLatch = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);

    try {
      Callable<Boolean> dispatchTask =
          () -> {
            readyLatch.countDown();
            startLatch.await();
            Optional<ReminderDelivery> delivery =
                notificationService.processReminder(null, reminder.id(), false);
            return delivery.isPresent();
          };

      Future<Boolean> f1 = executor.submit(dispatchTask);
      Future<Boolean> f2 = executor.submit(dispatchTask);

      readyLatch.await();
      startLatch.countDown();

      List<Boolean> dispatched = new ArrayList<>();
      dispatched.add(f1.get());
      dispatched.add(f2.get());

      assertThat(dispatched.stream().filter(Boolean::booleanValue).count()).isEqualTo(1);
      assertThat(reminderDeliveryRepository.countByReminderId(reminder.id())).isEqualTo(1);
      Reminder updated = reminderRepository.findById(reminder.id()).orElseThrow();
      assertThat(updated.getStatus()).isEqualTo(NotificationStatus.SENT);
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void shouldSupportExternalNonWhatsAppRemindersAndAutomaticExternalGeneration() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");
    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Company Alpha",
        "alpha@company.com",
        "alpha@login.com");
    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");

    // Customer without WhatsApp number
    CustomerResponse noWaCustomer =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Bob NoWhatsApp", null);
    ProductResponse service =
        createProduct(alphaTokens.accessToken(), "Consulting", 10, new BigDecimal("150.00"));
    LocalDate companyToday = LocalDate.now(clock.withZone(ZoneId.of("America/Sao_Paulo")));
    SaleResponse sale =
        createSale(
            alphaTokens.accessToken(),
            noWaCustomer.id(),
            service.id(),
            1,
            companyToday.plusDays(1),
            companyToday.plusDays(2));
    UUID installmentId = sale.installments().get(0).id();

    // Create EXTERNAL and EMAIL reminders without customer WhatsApp -> PENDING, external=true
    MvcResult extResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                noWaCustomer.id(),
                                installmentId,
                                NotificationChannel.EXTERNAL,
                                "Call customer directly",
                                null,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.channel").value("EXTERNAL"))
            .andExpect(jsonPath("$.external").value(true))
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andReturn();
    ReminderResponse externalReminder =
        objectMapper.readValue(extResult.getResponse().getContentAsString(), ReminderResponse.class);

    mockMvc
        .perform(
            post("/api/reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReminderRequest(
                            noWaCustomer.id(),
                            installmentId,
                            NotificationChannel.EMAIL,
                            "Send invoice via email",
                            null,
                            null,
                            false))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.channel").value("EMAIL"))
        .andExpect(jsonPath("$.external").value(true))
        .andExpect(jsonPath("$.status").value("PENDING"));

    // Scheduler must never dispatch external/non-WhatsApp reminders
    assertThat(reminderScheduler.processDueAndRetryableReminders()).isZero();
    mockMvc
        .perform(
            get("/api/reminders/{id}", externalReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"));

    // POST /send on external reminder -> 400 Bad Request
    mockMvc
        .perform(
            post("/api/reminders/{id}/send", externalReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isBadRequest());

    // POST /mark-sent with notes transitions to SENT + MANUAL_EXTERNAL delivery; second call -> 409
    mockMvc
        .perform(
            post("/api/reminders/{id}/mark-sent", externalReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new MarkReminderSentRequest("Sent via personal WhatsApp"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SENT"))
        .andExpect(jsonPath("$.sentAt").isNotEmpty())
        .andExpect(jsonPath("$.deliveries.length()").value(1))
        .andExpect(jsonPath("$.deliveries[0].providerName").value("MANUAL_EXTERNAL"))
        .andExpect(jsonPath("$.deliveries[0].status").value("SENT"))
        .andExpect(
            jsonPath("$.deliveries[0].providerResponse").value("Sent via personal WhatsApp"));

    mockMvc
        .perform(
            post("/api/reminders/{id}/mark-sent", externalReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new MarkReminderSentRequest("Duplicate"))))
        .andExpect(status().isConflict());

    // WHATSAPP reminder cannot use /mark-sent -> 400 Bad Request
    CustomerResponse waCustomer =
        createCustomer(
            alphaTokens.accessToken(), "39053344705", "Carol WhatsApp", "+5511988887777");
    MvcResult waCreateResult =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                waCustomer.id(),
                                null,
                                NotificationChannel.WHATSAPP,
                                "System WA reminder",
                                null,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.external").value(false))
            .andReturn();
    ReminderResponse waReminder =
        objectMapper.readValue(
            waCreateResult.getResponse().getContentAsString(), ReminderResponse.class);

    mockMvc
        .perform(
            post("/api/reminders/{id}/mark-sent", waReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isBadRequest());

    // Dispatch waReminder so it is no longer PENDING when testing scheduler against automatic EXTERNAL reminders
    mockMvc
        .perform(
            post("/api/reminders/{id}/send", waReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SENT"));

    // Create EXTERNAL reminder with sendImmediately=true -> immediately marked SENT
    mockMvc
        .perform(
            post("/api/reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReminderRequest(
                            noWaCustomer.id(),
                            null,
                            NotificationChannel.EXTERNAL,
                            "Already sent externally",
                            null,
                            null,
                            true))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("SENT"))
        .andExpect(jsonPath("$.deliveries[0].providerName").value("MANUAL_EXTERNAL"));

    // Filter externalOnly=true vs externalOnly=false
    mockMvc
        .perform(
            get("/api/reminders")
                .param("externalOnly", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3));

    mockMvc
        .perform(
            get("/api/reminders")
                .param("externalOnly", "false")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].channel").value("WHATSAPP"));

    // Automatic generation with defaultReminderChannel = EXTERNAL generates for customer without WhatsApp
    mockMvc
        .perform(
            put("/api/settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanySettingsRequest(
                            true,
                            3,
                            3,
                            3,
                            2,
                            "America/Sao_Paulo",
                            NotificationChannel.EXTERNAL))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.defaultReminderChannel").value("EXTERNAL"));

    mockMvc
        .perform(
            post("/api/reminders/generate-automatic")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.generatedCount").value(1));

    mockMvc
        .perform(
            get("/api/reminders")
                .param("triggerType", "AUTOMATIC")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].channel").value("EXTERNAL"))
        .andExpect(jsonPath("$[0].external").value(true))
        .andExpect(jsonPath("$[0].status").value("PENDING"));

    // Scheduler still must not dispatch the generated EXTERNAL reminder
    assertThat(reminderScheduler.processDueAndRetryableReminders()).isZero();
    mockMvc
        .perform(
            get("/api/reminders")
                .param("triggerType", "AUTOMATIC")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].status").value("PENDING"));
  }

  private SaleResponse createSale(
      String token,
      UUID customerId,
      UUID productId,
      int installmentCount,
      LocalDate firstDueDate,
      LocalDate secondDueDate)
      throws Exception {
    int intervalDays =
        Math.max(1, (int) java.time.temporal.ChronoUnit.DAYS.between(firstDueDate, secondDueDate));
    MvcResult result =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerId,
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(productId, 1)),
                                installmentCount,
                                firstDueDate,
                                intervalDays,
                                true))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(result.getResponse().getContentAsString(), SaleResponse.class);
  }

  private CustomerResponse createCustomer(
      String token, String cpf, String name, String whatsapp) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, whatsapp, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(String token, String name, int quantity, BigDecimal price)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest(name, quantity, price))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), ProductResponse.class);
  }

  private AuthTokenResponse login(String endpoint, String email, String password) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private UUID createCompany(
      String adminAccessToken,
      String taxId,
      String name,
      String companyEmail,
      String accountEmail)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/admin/companies")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCompanyRequest(
                                taxId,
                                name,
                                companyEmail,
                                null,
                                null,
                                accountEmail,
                                "CompanyPass123!"))))
            .andExpect(status().isCreated())
            .andReturn();
    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }
}
