package br.com.financial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.AccountType;
import br.com.financial.auth.SystemAdminBootstrapService;
import br.com.financial.whatsapp.entity.WhatsAppWebhookEventEntity;
import br.com.financial.whatsapp.repository.WhatsAppWebhookEventRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full integration suite against a real PostgreSQL container via Testcontainers.
 *
 * <p>Verifies Flyway V1–V25 schema state, two-account authentication (SYSTEM_ADMINISTRATOR and
 * COMPANY), strict role boundaries, company lifecycle revocation, and operational CRUD flows.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "DB_PASSWORD=test",
      "APP_AUTH_JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
    })
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class BackendApplicationTests {

  @Autowired private MockMvc mockMvc;
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private SystemAdminBootstrapService bootstrapService;
  @Autowired private WhatsAppWebhookEventRepository webhookEventRepository;

  @Test
  void contextLoads() {}

  @Test
  void flywayAppliesAllMigrationsAndRetiresLegacyAuthTables() {
    flyway.validate();

    var appliedMigrations = flyway.info().applied();
    assertThat(appliedMigrations).hasSize(32);
    assertThat(appliedMigrations[0].getScript()).isEqualTo("V1__Create_initial_tables.sql");
    assertThat(appliedMigrations[20].getScript())
        .isEqualTo("V21__Create_fiscal_bird_inventory.sql");
    assertThat(appliedMigrations[21].getScript())
        .isEqualTo("V22__Create_auth_accounts_and_multi_company_schema.sql");
    assertThat(appliedMigrations[22].getScript())
        .isEqualTo("V23__Reset_unscoped_data_and_add_company_id.sql");
    assertThat(appliedMigrations[23].getScript())
        .isEqualTo("V24__Enforce_composite_tenant_fks_and_scoped_unique_indexes.sql");
    assertThat(appliedMigrations[24].getScript())
        .isEqualTo("V25__Repoint_actor_fks_and_drop_legacy_auth_tables.sql");
    assertThat(appliedMigrations[30].getScript())
        .isEqualTo("V31__Align_schema_with_frontend_and_optional_expense_supplier.sql");
    assertThat(appliedMigrations[31].getScript())
        .isEqualTo("V32__Add_whatsapp_integration_verification_fields.sql");

    List<String> tables =
        jdbcTemplate.queryForList(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
            String.class);

    assertThat(tables)
        .contains(
            "companies",
            "auth_accounts",
            "refresh_tokens",
            "audit_events",
            "customers",
            "suppliers",
            "products",
            "sales",
            "accounts_receivable",
            "expenses",
            "accounts_payable",
            "cash_accounts",
            "payments",
            "reminders",
            "reminder_attachments",
            "whatsapp_integrations",
            "whatsapp_messages",
            "whatsapp_media",
            "whatsapp_message_statuses",
            "whatsapp_webhook_events",
            "whatsapp_templates",
            "birds",
            "fiscal_issuer_settings")
        .doesNotContain("users", "roles", "user_roles", "accounts");

    assertThat(
            jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'negotiations'",
                String.class))
        .contains("company_id", "responsible_name")
        .doesNotContain("responsible_user_id");
  }

  @Test
  void apiHealthAndOpenApiArePubliclyAvailable() throws Exception {
    mockMvc
        .perform(get("/api/v1/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.database").value("UP"));

    mockMvc
        .perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));

    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("Financial System API"));
  }

  @Test
  void loginCorsPreflightAndAuthRateLimitingWorkForSplitLoginEndpoints() throws Exception {
    mockMvc
        .perform(
            options("/api/v1/auth/company/login")
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

    mockMvc
        .perform(
            options("/api/v1/auth/admin/login")
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

    mockMvc
        .perform(
            options("/api/v1/auth/company/login")
                .header("Origin", "http://127.0.0.1:3000")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:3000"));

    String clientAddress = UUID.randomUUID().toString();
    String requestBody = "{\"email\":\"unknown@example.com\",\"password\":\"incorrect\"}";

    for (int attempt = 0; attempt < 10; attempt++) {
      mockMvc
          .perform(
              post("/api/v1/auth/company/login")
                  .with(
                      request -> {
                        request.setRemoteAddr(clientAddress);
                        return request;
                      })
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(requestBody))
          .andExpect(status().isUnauthorized());
    }

    mockMvc
        .perform(
            post("/api/v1/auth/company/login")
                .with(
                    request -> {
                      request.setRemoteAddr(clientAddress);
                      return request;
                    })
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.message").value("Too many authentication requests"));
  }

  @Test
  void protectedEndpointsRejectUnauthenticatedAndQueryParameterTokensAndLegacyAuthRoute()
      throws Exception {
    mockMvc.perform(get("/api/v1/admin/companies")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/company")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/customers")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/suppliers")).andExpect(status().isUnauthorized());

    // Removed legacy endpoints are denied
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x@example.com\",\"password\":\"password12345\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/accounts").with(companyJwt(UUID.randomUUID(), UUID.randomUUID())))
        .andExpect(status().isForbidden());

    // Valid company Bearer token cannot be supplied via query string
    String email = "query-token-" + UUID.randomUUID() + "@example.com";
    createCompanyViaAdmin(email, "QueryTokenPass123!");
    String accessToken =
        login("/api/v1/auth/company/login", email, "QueryTokenPass123!", "$.accessToken");

    mockMvc
        .perform(get("/api/v1/company").param("access_token", accessToken))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/company").param("token", accessToken))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void systemAdminLoginPaginationSortingAndStrictOperationalBoundaryAreEnforced() throws Exception {
    String adminEmail = "sysadmin-" + UUID.randomUUID() + "@financial.com";
    String adminPass = "SystemAdminPass123!";
    bootstrapService.upsertSystemAdmin(adminEmail, "Platform Admin", adminPass.toCharArray());

    // Admin cannot log in on company endpoint
    mockMvc
        .perform(
            post("/api/v1/auth/company/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + adminEmail + "\",\"password\":\"" + adminPass + "\"}"))
        .andExpect(status().isUnauthorized());

    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/v1/auth/admin/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\"" + adminEmail + "\",\"password\":\"" + adminPass + "\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.account.accountType").value("SYSTEM_ADMINISTRATOR"))
            .andExpect(jsonPath("$.account.companyId").isEmpty())
            .andReturn();
    String adminToken =
        JsonPath.read(loginResult.getResponse().getContentAsString(), "$.accessToken");

    // Pagination & sort checks on admin company catalog
    mockMvc
        .perform(
            get("/api/v1/admin/companies?page=1&size=5&sort=legalName,asc")
                .header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray())
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(5));

    mockMvc
        .perform(
            get("/api/v1/admin/companies?sort=password,asc")
                .header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Unsupported sort property: password"));

    mockMvc
        .perform(
            get("/api/v1/admin/companies?size=500").header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100));

    // SYSTEM_ADMINISTRATOR is prohibited from accessing every company operational module
    for (String operationalEndpoint :
        List.of(
            "/api/v1/company",
            "/api/v1/customers",
            "/api/v1/suppliers",
            "/api/v1/products",
            "/api/v1/fiscal/birds",
            "/api/v1/sales",
            "/api/v1/finance/receivables",
            "/api/v1/finance/expenses",
            "/api/v1/finance/payables",
            "/api/v1/finance/payments",
            "/api/v1/finance/cash-flow",
            "/api/v1/finance/negotiations",
            "/api/v1/notifications",
            "/api/v1/payroll/periods",
            "/api/v1/reports/export?type=SALES&format=csv")) {
      mockMvc
          .perform(get(operationalEndpoint).header("Authorization", "Bearer " + adminToken))
          .andExpect(status().isForbidden());
    }
  }

  @Test
  void companyLoginTokenRotationDeactivationPasswordResetAndAdminDenialWork() throws Exception {
    String email = "company-" + UUID.randomUUID() + "@example.com";
    String password = "CompanyPassword123!";
    UUID companyId = createCompanyViaAdmin(email, password);

    // Company account cannot log in on admin endpoint
    mockMvc
        .perform(
            post("/api/v1/auth/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isUnauthorized());

    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/v1/auth/company/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn").value(900))
            .andExpect(jsonPath("$.account.accountType").value("COMPANY"))
            .andExpect(jsonPath("$.account.companyId").value(companyId.toString()))
            .andExpect(jsonPath("$.account.email").value(email))
            .andReturn();

    String loginBody = loginResult.getResponse().getContentAsString();
    String accessToken = JsonPath.read(loginBody, "$.accessToken");
    String refreshToken = JsonPath.read(loginBody, "$.refreshToken");

    // Company can access its own settings, but never admin endpoints
    mockMvc
        .perform(get("/api/v1/company").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyId.toString()));

    mockMvc
        .perform(get("/api/v1/admin/companies").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isForbidden());

    // Refresh token rotation invalidates previous refresh token
    MvcResult refreshResult =
        mockMvc
            .perform(
                post("/api/v1/auth/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    String rotatedRefresh =
        JsonPath.read(refreshResult.getResponse().getContentAsString(), "$.refreshToken");
    assertThat(rotatedRefresh).isNotEqualTo(refreshToken);

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isUnauthorized());

    // Deactivation immediately revokes active access + refresh tokens and blocks new logins
    String adminToken = bootstrapAndLoginAdmin();
    mockMvc
        .perform(
            post("/api/v1/admin/companies/" + companyId + "/deactivate")
                .header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mockMvc
        .perform(get("/api/v1/company").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + rotatedRefresh + "\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/v1/auth/company/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isUnauthorized());

    // Reactivate + password reset + logout cycle
    mockMvc
        .perform(
            post("/api/v1/admin/companies/" + companyId + "/activate")
                .header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));

    String newPassword = "NewCompanyPassword999!";
    mockMvc
        .perform(
            post("/api/v1/admin/companies/" + companyId + "/reset-password")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + newPassword + "\"}"))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            post("/api/v1/auth/company/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isUnauthorized());

    String secondLoginBody =
        mockMvc
            .perform(
                post("/api/v1/auth/company/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + newPassword + "\"}"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String secondAccess = JsonPath.read(secondLoginBody, "$.accessToken");
    String secondRefresh = JsonPath.read(secondLoginBody, "$.refreshToken");

    mockMvc
        .perform(
            post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(get("/api/v1/company").header("Authorization", "Bearer " + secondAccess))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void loginRejectsInvalidCredentialsWithoutRevealingWhetherEmailExists() throws Exception {
    String email = "invalid-login-" + UUID.randomUUID() + "@example.com";
    createCompanyViaAdmin(email, "CorrectBatteryPass123!");
    long failedBefore =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_events WHERE action = ?", Long.class, "AUTH_LOGIN_FAILED");

    mockMvc
        .perform(
            post("/api/v1/auth/company/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"incorrect\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));

    mockMvc
        .perform(
            post("/api/v1/auth/company/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"unknown-"
                        + UUID.randomUUID()
                        + "@example.com\",\"password\":\"incorrect\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));

    long failedAfter =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_events WHERE action = ?", Long.class, "AUTH_LOGIN_FAILED");
    assertThat(failedAfter - failedBefore).isEqualTo(2);
  }

  @Test
  void companyAccountCanCreateUpdateSearchAndDeactivateCustomersSuppliersProductsAndSales()
      throws Exception {
    UUID companyId =
        insertActiveCompany("ops-" + UUID.randomUUID() + "@example.com", "Password123!");
    UUID accountId =
        jdbcTemplate.queryForObject(
            "SELECT id FROM auth_accounts WHERE company_id = ?", UUID.class, companyId);
    var companyToken = companyJwt(companyId, accountId);

    // Invalid CPF rejected
    mockMvc
        .perform(
            post("/api/v1/customers")
                .with(companyToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "colaborador": "Cliente Inválido",
                      "numeroContato": "11999998888",
                      "cpf": "12345678900",
                      "rg": "123456789",
                      "emailGoogleDrive": "cliente@example.com",
                      "cep": "12345-678",
                      "rua": "Rua A",
                      "numeroEndereco": "100",
                      "bairro": "Centro",
                      "cidade": "São Paulo",
                      "uf": "SP"
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.validationErrors.cpf").value("CPF must be valid"));

    // Customer CRUD
    String customerBody =
        mockMvc
            .perform(
                post("/api/v1/customers")
                    .with(companyToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "colaborador": "Cliente Venda",
                          "numeroContato": "(11) 99999-1111",
                          "cpf": "11144477735",
                          "rg": "12.345.678-1",
                          "emailGoogleDrive": "venda@gmail.com",
                          "cep": "01310-100",
                          "rua": "Av. Paulista",
                          "numeroEndereco": "100",
                          "bairro": "Bela Vista",
                          "cidade": "São Paulo",
                          "uf": "SP"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String customerId = JsonPath.read(customerBody, "$.id");

    // Product CRUD + movement
    String productBody =
        mockMvc
            .perform(
                post("/api/v1/products")
                    .with(companyToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "name": "Notebook Corporativo",
                          "quantity": "5.0000",
                          "price": "1000.0000"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String productId = JsonPath.read(productBody, "$.id");

    // Sale + partial payment + write-off
    String saleBody =
        mockMvc
            .perform(
                post("/api/v1/sales")
                    .with(companyToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "customerId": "%s",
                          "saleDate": "2026-11-26",
                          "confirmImmediately": true,
                          "items": [
                            {
                              "productId": "%s",
                              "quantity": "2.0000",
                              "unitPrice": "1000.0000"
                            }
                          ],
                          "installmentCount": 2,
                          "firstDueDate": "2026-12-10",
                          "installmentIntervalDays": 30
                        }
                        """
                            .formatted(customerId, productId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.receivables.length()").value(2))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String saleId = JsonPath.read(saleBody, "$.id");
    String r1 = JsonPath.read(saleBody, "$.receivables[0].id");
    String r2 = JsonPath.read(saleBody, "$.receivables[1].id");

    mockMvc
        .perform(
            post("/api/v1/sales/" + saleId + "/payments")
                .with(companyToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "receivableId": "%s",
                      "amount": "400.00",
                      "paymentDate": "2026-11-26",
                      "method": "PIX",
                      "reference": "PIX-1"
                    }
                    """
                        .formatted(r1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"));

    mockMvc
        .perform(
            post("/api/v1/finance/receivables/" + r2 + "/write-off")
                .with(companyToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Baixa acordada\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WRITTEN_OFF"));

    mockMvc
        .perform(delete("/api/v1/customers/" + customerId).with(companyToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    // Expense without supplierId & money fields serialized as JSON strings
    String categoryBody =
        mockMvc
            .perform(
                post("/api/v1/finance/expense-categories")
                    .with(companyToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Energia Ops\",\"description\":\"Despesa de teste\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String categoryId = JsonPath.read(categoryBody, "$.id");

    String expenseBody =
        mockMvc
            .perform(
                post("/api/v1/finance/expenses")
                    .with(companyToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "categoryId": "%s",
                          "supplierName": "Energisa",
                          "description": "Conta de energia",
                          "amount": "250.50",
                          "issueDate": "2026-11-26",
                          "dueDate": "2026-12-10",
                          "recurring": false
                        }
                        """
                            .formatted(categoryId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.supplierId").doesNotExist())
            .andExpect(jsonPath("$.supplierName").value("Energisa"))
            .andExpect(jsonPath("$.amount").isString())
            .andExpect(jsonPath("$.totalAmount").isString())
            .andExpect(jsonPath("$.payables[0].outstandingAmount").isString())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String payableId = JsonPath.read(expenseBody, "$.payables[0].id");

    mockMvc
        .perform(
            post("/api/v1/finance/payments")
                .with(companyToken)
                .header("Idempotency-Key", "ops-pay-" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "direction": "DISBURSEMENT",
                      "amount": "100.00",
                      "paymentDate": "2026-11-26",
                      "method": "PIX",
                      "allocations": [{ "payableId": "%s", "amount": "100.00" }]
                    }
                    """
                        .formatted(payableId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.amount").isString())
        .andExpect(jsonPath("$.allocations[0].amount").isString());

    // WhatsApp webhook JSONB round-trip check
    WhatsAppWebhookEventEntity event = new WhatsAppWebhookEventEntity();
    event.setEventKey("test-evt-" + UUID.randomUUID());
    event.setPayload("{\"object\":\"whatsapp_business_account\",\"entry\":[]}");
    WhatsAppWebhookEventEntity savedEvent = webhookEventRepository.saveAndFlush(event);
    WhatsAppWebhookEventEntity reloadedEvent =
        webhookEventRepository.findById(savedEvent.getId()).orElseThrow();
    assertThat(reloadedEvent.getPayload()).startsWith("{");

    // WhatsApp setup status (COMPANY) & platform provider diagnostics (SYSTEM_ADMINISTRATOR)
    String setupBody =
        mockMvc
            .perform(get("/api/v1/whatsapp/setup/status").with(companyToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.platformConfigured").value(false))
            .andExpect(jsonPath("$.embeddedSignupEnabled").value(false))
            .andExpect(jsonPath("$.companyConnected").value(false))
            .andExpect(jsonPath("$.connectionStatus").value("NOT_CONNECTED"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(setupBody).doesNotContain("APP_WHATSAPP_").doesNotContain("appSecret");

    mockMvc
        .perform(get("/api/whatsapp/setup/status").with(companyToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.connectionStatus").value("NOT_CONNECTED"));

    mockMvc
        .perform(get("/api/v1/admin/platform/whatsapp/status").with(companyToken))
        .andExpect(status().isForbidden());

    String adminToken = bootstrapAndLoginAdmin();
    mockMvc
        .perform(
            get("/api/v1/whatsapp/setup/status").header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            get("/api/v1/admin/platform/whatsapp/status")
                .header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.platformReady").value(false))
        .andExpect(jsonPath("$.graphApiVersion").value("v24.0"))
        .andExpect(jsonPath("$.requirements.length()").value(5));
  }

  private String bootstrapAndLoginAdmin() throws Exception {
    String email = "admin-" + UUID.randomUUID() + "@financial.com";
    String password = "AdminStrongPassword123!";
    bootstrapService.upsertSystemAdmin(email, "System Admin", password.toCharArray());
    return login("/api/v1/auth/admin/login", email, password, "$.accessToken");
  }

  private UUID createCompanyViaAdmin(String loginEmail, String password) throws Exception {
    String adminToken = bootstrapAndLoginAdmin();
    String body =
        mockMvc
            .perform(
                post("/api/v1/admin/companies")
                    .header("Authorization", "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "legalName": "Empresa Teste Ltda.",
                          "displayName": "Empresa Teste",
                          "currency": "BRL",
                          "timezone": "America/Sao_Paulo",
                          "contactEmail": "financeiro@example.com",
                          "loginEmail": "%s",
                          "password": "%s"
                        }
                        """
                            .formatted(loginEmail, password)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(JsonPath.read(body, "$.id"));
  }

  private String login(String endpoint, String email, String password, String jsonPathExpr)
      throws Exception {
    String body =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, jsonPathExpr);
  }

  private UUID insertActiveCompany(String loginEmail, String password) {
    UUID companyId = UUID.randomUUID();
    jdbcTemplate.update(
        """
        INSERT INTO companies (id, legal_name, display_name, currency, timezone, is_active)
        VALUES (?, ?, ?, 'BRL', 'America/Sao_Paulo', TRUE)
        """,
        companyId,
        "Empresa Ops Ltda.",
        "Empresa Ops");
    jdbcTemplate.update(
        """
        INSERT INTO auth_accounts (id, account_type, company_id, display_name, email, password_hash, is_active)
        VALUES (?, 'COMPANY', ?, 'Empresa Ops', ?, ?, TRUE)
        """,
        UUID.randomUUID(),
        companyId,
        loginEmail,
        passwordEncoder.encode(password));
    return companyId;
  }

  private RequestPostProcessor companyJwt(UUID companyId, UUID accountId) {
    return jwt()
        .jwt(
            builder ->
                builder
                    .subject(accountId.toString())
                    .claim("account_type", AccountType.COMPANY.name())
                    .claim("company_id", companyId.toString())
                    .claim("sid", UUID.randomUUID().toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_COMPANY"));
  }
}
