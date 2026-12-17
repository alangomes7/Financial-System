package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.inventory.dto.CreateStockMovementRequest;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.notification.service.NotificationService;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.MarkReminderSentRequest;
import br.com.financial.reminder.dto.ReminderDeliveryResponse;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.repository.ReminderRepository;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteCoreWorkflowsIntegrationTest extends AbstractSqliteIntegrationTest {

  @Autowired private ReminderRepository reminderRepository;
  @Autowired private NotificationService notificationService;
  @Autowired private Clock clock;

  @Test
  void shouldExecuteFullBusinessWorkflowsTransactionBoundariesAndIsolationOnSqlite()
      throws Exception {
    seedSystemAdmin("admin@desktop.local", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@desktop.local", "AdminPass123!");

    // Create two companies to verify multi-tenant isolation on SQLite as well
    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Desktop Alpha",
        "alpha@company.local",
        "alpha@login.local");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Desktop Beta",
        "beta@company.local",
        "beta@login.local");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.local", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.local", "CompanyPass123!");

    // Verify /api/auth/me and token refresh
    mockMvc
        .perform(
            get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("alpha@login.local"))
        .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"));

    mockMvc
        .perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(alphaTokens.refreshToken()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty());

    // Customers: create, search (case-insensitive & CPF digits), soft delete, recreate
    CustomerResponse alice =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Alice Oliveira", "+5511999990001");

    mockMvc
        .perform(
            get("/api/customers")
                .param("search", "alice")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(alice.id().toString()));

    mockMvc
        .perform(
            get("/api/customers")
                .param("search", "52998")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].cpf").value("52998224725"));

    CustomerResponse tempCustomer =
        createCustomer(alphaTokens.accessToken(), "11144477735", "Temp Customer", null);
    mockMvc
        .perform(
            delete("/api/customers/{id}", tempCustomer.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isNoContent());

    createCustomer(alphaTokens.accessToken(), "11144477735", "Recreated Customer", null);

    // Products & Inventory PURCHASE movement
    ProductResponse widget =
        createProduct(alphaTokens.accessToken(), "Widget Pro", 5, new BigDecimal("19.99"));

    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            widget.id(), StockMovementType.PURCHASE, 2, "Restock"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.previousQuantity").value(5))
        .andExpect(jsonPath("$.newQuantity").value(7));

    // Sale 1 (DRAFT -> CONFIRMED): 3 * 19.99 = 59.97 split across 3 installments
    // First installment is overdue (today - 2 days) to exercise overdue report + LocalDate ordering
    LocalDate today = LocalDate.now(clock);
    SaleResponse sale1 =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            widget.id(),
            3,
            3,
            today.minusDays(2),
            false);
    assertThat(sale1.totalAmount()).isEqualByComparingTo("59.97");
    assertThat(sale1.installments()).hasSize(3);
    assertThat(sale1.installments().get(0).dueDate()).isEqualTo(today.minusDays(2));

    // Confirm Sale 1 -> stock drops 7 -> 4
    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", sale1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));

    mockMvc
        .perform(
            get("/api/products/{id}", widget.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(4));

    // Sale 2 (DRAFT requiring 5 units, but only 4 remain) -> confirm must fail & roll back cleanly
    SaleResponse oversizedDraft =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            widget.id(),
            5,
            1,
            today.plusDays(15),
            false);

    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", oversizedDraft.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            get("/api/sales/{id}", oversizedDraft.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DRAFT"));

    mockMvc
        .perform(
            get("/api/products/{id}", widget.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(4));

    // Sale 3 (CONFIRMED 2 units -> stock 4 -> 2, then CANCELLED -> stock restored 2 -> 4)
    SaleResponse cancellableSale =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            widget.id(),
            2,
            1,
            today.plusDays(10),
            true);
    assertThat(cancellableSale.status().name()).isEqualTo("CONFIRMED");

    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", cancellableSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    mockMvc
        .perform(
            get("/api/products/{id}", widget.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(4));

    // Partial & full installment payments
    UUID inst1Id = sale1.installments().get(0).id();
    BigDecimal inst1Amount = sale1.installments().get(0).amount(); // 19.99

    PaymentResponse partialPay =
        registerPayment(
            alphaTokens.accessToken(),
            inst1Id,
            new BigDecimal("10.00"),
            PaymentMethod.PIX);
    assertThat(partialPay.amount()).isEqualByComparingTo("10.00");

    mockMvc
        .perform(
            get("/api/installments/{id}", inst1Id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.paidAmount").value(10.00))
        .andExpect(jsonPath("$.outstandingBalance").value(9.99));

    // Overpayment rejected
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", inst1Id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("10.00"), PaymentMethod.CASH, null, null, null))))
        .andExpect(status().isConflict());

    // Pay remaining balance -> PAID
    BigDecimal remaining = inst1Amount.subtract(new BigDecimal("10.00"));
    PaymentResponse finalPay =
        registerPayment(alphaTokens.accessToken(), inst1Id, remaining, PaymentMethod.CASH);

    mockMvc
        .perform(
            get("/api/installments/{id}", inst1Id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PAID"))
        .andExpect(jsonPath("$.outstandingBalance").value(0.00));

    // Cancel final payment -> recalculates back to PARTIALLY_PAID
    mockMvc
        .perform(
            post("/api/payments/{id}/cancel", finalPay.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(new PaymentActionRequest("Cashier mistake"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    mockMvc
        .perform(
            get("/api/installments/{id}", inst1Id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.overdue").value(true));

    // Dashboard & reports
    mockMvc
        .perform(
            get("/api/dashboard/financial-summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.confirmedSalesCount").value(1))
        .andExpect(jsonPath("$.totalSalesAmount").value(59.97))
        .andExpect(jsonPath("$.totalReceivedPayments").value(10.00))
        .andExpect(jsonPath("$.totalOutstandingBalance").value(49.97));

    mockMvc
        .perform(
            get("/api/dashboard/overdue-installments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].installmentId").value(inst1Id.toString()));

    mockMvc
        .perform(
            get("/api/dashboard/monthly-report")
                .param("year", String.valueOf(today.getYear()))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.annualSalesAmount").value(59.97))
        .andExpect(jsonPath("$.annualReceivedAmount").value(10.00));

    mockMvc
        .perform(
            get("/api/dashboard/inventory-report")
                .param("lowStockThreshold", "5")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lowStockCount").value(1));

    // Settings + EXTERNAL reminder + REQUIRES_NEW Mock dispatch on SQLite
    mockMvc
        .perform(
            put("/api/settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanySettingsRequest(
                            true, 3, 3, 5, 2, "America/Sao_Paulo", NotificationChannel.EXTERNAL))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.defaultReminderChannel").value("EXTERNAL"));

    ReminderResponse externalReminder =
        createReminder(
            alphaTokens.accessToken(),
            alice.id(),
            inst1Id,
            NotificationChannel.EXTERNAL,
            "Please pay installment #1",
            null);

    mockMvc
        .perform(
            post("/api/reminders/{id}/mark-sent", externalReminder.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new MarkReminderSentRequest("Sent offline"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SENT"));

    ReminderResponse dueWhatsAppReminder =
        createReminder(
            alphaTokens.accessToken(),
            alice.id(),
            inst1Id,
            NotificationChannel.WHATSAPP,
            "Scheduled WhatsApp reminder",
            Instant.now(clock).minusSeconds(30));

    List<UUID> dueIds =
        reminderRepository.findDueOrRetryableReminderIds(Instant.now(clock), 10);
    assertThat(dueIds).contains(dueWhatsAppReminder.id());

    // Exercises Propagation.REQUIRES_NEW against SQLite Hikari pool + WAL
    var delivery = notificationService.processReminder(null, dueWhatsAppReminder.id(), false);
    assertThat(delivery).isPresent();
    assertThat(delivery.get().getStatus()).isEqualTo(NotificationStatus.SENT);

    List<ReminderDeliveryResponse> deliveries =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reminders/{id}/deliveries", dueWhatsAppReminder.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            objectMapper
                .getTypeFactory()
                .constructCollectionType(List.class, ReminderDeliveryResponse.class));
    assertThat(deliveries).hasSize(1);

    // Cross-tenant isolation check
    mockMvc
        .perform(
            get("/api/customers/{id}", alice.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            get("/api/sales/{id}", sale1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());
  }

  private AuthTokenResponse login(String endpoint, String email, String password) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private void createCompany(
      String adminToken,
      String taxId,
      String name,
      String companyEmail,
      String accountEmail)
      throws Exception {
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            taxId,
                            name,
                            companyEmail,
                            "+5511999990000",
                            null,
                            accountEmail,
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());
  }

  private CustomerResponse createCustomer(
      String token, String cpf, String name, String whatsapp) throws Exception {
    MvcResult res =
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
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(
      String token, String name, int quantity, BigDecimal price) throws Exception {
    MvcResult res =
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
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private SaleResponse createSale(
      String token,
      UUID customerId,
      UUID productId,
      int quantity,
      int installmentCount,
      LocalDate firstDueDate,
      boolean confirm)
      throws Exception {
    MvcResult res =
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
                                "Desktop SQLite test sale",
                                List.of(new CreateSaleItemRequest(productId, quantity)),
                                installmentCount,
                                firstDueDate,
                                30,
                                confirm))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }

  private PaymentResponse registerPayment(
      String token, UUID installmentId, BigDecimal amount, PaymentMethod method)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/installments/{id}/payments", installmentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreatePaymentRequest(amount, method, null, null, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), PaymentResponse.class);
  }

  private ReminderResponse createReminder(
      String token,
      UUID customerId,
      UUID installmentId,
      NotificationChannel channel,
      String message,
      Instant scheduledAt)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                customerId,
                                installmentId,
                                channel,
                                message,
                                scheduledAt,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ReminderResponse.class);
  }
}
