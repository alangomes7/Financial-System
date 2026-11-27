package br.com.financial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Starts the full application against a real PostgreSQL container.
 *
 * <p>Requires Docker. The test is skipped (not failed) when Docker is unavailable; CI always
 * provides Docker, so it always runs there.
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

  @Test
  void contextLoads() {}

  @Test
  void flywayAppliesMigrationsToCleanDatabase() {
    flyway.validate();

    var appliedMigrations = flyway.info().applied();
    assertThat(appliedMigrations).hasSize(14);
    assertThat(appliedMigrations[0].getScript()).isEqualTo("V1__Create_initial_tables.sql");
    assertThat(appliedMigrations[1].getScript()).isEqualTo("V2__Create_users_table.sql");
    assertThat(appliedMigrations[2].getScript())
        .isEqualTo("V3__Create_roles_and_user_roles_tables.sql");
    assertThat(appliedMigrations[3].getScript()).isEqualTo("V4__Create_refresh_tokens_table.sql");
    assertThat(appliedMigrations[4].getScript()).isEqualTo("V5__Create_companies_table.sql");
    assertThat(appliedMigrations[5].getScript()).isEqualTo("V6__Create_audit_events_table.sql");
    assertThat(appliedMigrations[6].getScript())
        .isEqualTo("V7__Create_superuser_role_and_user.sql");
    assertThat(appliedMigrations[7].getScript()).isEqualTo("V8__Create_customers_table.sql");
    assertThat(appliedMigrations[8].getScript())
        .isEqualTo("V9__Update_customers_for_colaborador.sql");
    assertThat(appliedMigrations[9].getScript()).isEqualTo("V10__Create_suppliers_table.sql");
    assertThat(appliedMigrations[10].getScript())
        .isEqualTo("V11__Add_supplier_payment_details.sql");
    assertThat(appliedMigrations[11].getScript())
        .isEqualTo("V12__Create_products_and_inventory_movements.sql");
    assertThat(appliedMigrations[12].getScript()).isEqualTo("V13__Create_invoice_line_items.sql");
    assertThat(appliedMigrations[13].getScript())
        .isEqualTo("V14__Create_sales_and_receivables.sql");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class))
        .contains(
            "users",
            "accounts",
            "roles",
            "user_roles",
            "companies",
            "audit_events",
            "customers",
            "suppliers",
            "products",
            "inventory_movements",
            "invoice_line_items",
            "sales",
            "sale_items",
            "sale_installment_schedules",
            "accounts_receivable",
            "payments",
            "payment_allocations",
            "write_offs",
            "flyway_schema_history");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'suppliers'",
                String.class))
        .contains(
            "bank_name",
            "bank_branch",
            "bank_account",
            "pix_key",
            "preferred_payment_method",
            "default_payment_term_days");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'customers'",
                String.class))
        .contains(
            "colaborador",
            "numero_contato",
            "cpf",
            "legacy_document",
            "legacy_phone",
            "legacy_email",
            "rg",
            "email_google_drive",
            "cep",
            "rua",
            "numero_endereco",
            "complemento",
            "bairro",
            "cidade",
            "uf",
            "ctf",
            "criatorio");
    assertThat(
            jdbcTemplate.queryForList(
                """
                                                                SELECT column_name FROM information_schema.columns
                                                                WHERE table_schema = 'public' AND table_name = 'users'
                                                                """,
                String.class))
        .contains("password_hash", "is_active", "created_at", "updated_at")
        .doesNotContain("role");
    assertThat(jdbcTemplate.queryForList("SELECT name FROM roles", String.class))
        .containsExactlyInAnyOrder("ADMINISTRATOR", "CUSTOMER", "SUPERUSER");
  }

  @Test
  void apiHealthReportsDatabaseUp() throws Exception {
    mockMvc
        .perform(get("/api/v1/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.database").value("UP"));
  }

  @Test
  void actuatorHealthIsUp() throws Exception {
    mockMvc
        .perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void openApiSpecificationIsPubliclyAvailable() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("Financial System API"));
  }

  @Test
  void loginCorsPreflightIsHandledBeforeAuthentication() throws Exception {
    mockMvc
        .perform(
            options("/api/v1/auth/login")
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
  }

  @Test
  void rateLimitsRepeatedLoginRequestsFromTheSameClientAddress() throws Exception {
    String clientAddress = UUID.randomUUID().toString();
    String requestBody =
        """
                                {"email":"unknown@example.com","password":"incorrect"}
                                """;

    for (int attempt = 0; attempt < 10; attempt++) {
      mockMvc
          .perform(
              post("/api/v1/auth/login")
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
            post("/api/v1/auth/login")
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
  @WithMockUser(roles = "ADMINISTRATOR")
  void accountListUsesPaginationEnvelopeAndRequestedSorting() throws Exception {
    mockMvc
        .perform(get("/api/v1/accounts?page=1&size=5&sort=accountNumber,asc"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray())
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(5))
        .andExpect(jsonPath("$.totalElements").value(0))
        .andExpect(jsonPath("$.totalPages").value(0));
  }

  @Test
  @WithMockUser(roles = "ADMINISTRATOR")
  void accountListRejectsUnsupportedSortProperties() throws Exception {
    mockMvc
        .perform(get("/api/v1/accounts?sort=password,asc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Unsupported sort property: password"));
  }

  @Test
  @WithMockUser(roles = "ADMINISTRATOR")
  void accountListCapsPageSizeAtOneHundred() throws Exception {
    mockMvc
        .perform(get("/api/v1/accounts?size=500"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100));
  }

  @Test
  @WithMockUser(roles = "ADMINISTRATOR")
  void paymentReportsAcceptOptionalDateFilters() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/finance/payments")
                .param("dateFrom", "2026-11-01")
                .param("dateTo", "2026-11-30"))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/v1/finance/payments").param("dateFrom", "2026-11-01"))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/v1/finance/payments").param("dateTo", "2026-11-30"))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            get("/api/v1/finance/cash-flow")
                .param("dateFrom", "2026-11-01")
                .param("dateTo", "2026-11-30"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dailyMovements").isArray());
    mockMvc
        .perform(get("/api/v1/finance/cash-flow").param("dateFrom", "2026-11-01"))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/v1/finance/cash-flow").param("dateTo", "2026-11-30"))
        .andExpect(status().isOk());
  }

  @Test
  void protectedEndpointsRejectUnauthenticatedRequests() throws Exception {
    mockMvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/company")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/customers")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/suppliers")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(post("/api/v1/users/" + UUID.randomUUID() + "/deactivate"))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/accounts").param("access_token", "invalid-or-valid-query-token"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void queryParameterTokensAreRejectedEvenWhenSignedAndValid() throws Exception {
    String email = "query-token-" + UUID.randomUUID() + "@example.com";
    insertUser(email, "correct horse battery staple", true);

    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                                                                                                {"email":"%s","password":"correct horse battery staple"}
                                                                                                """
                            .formatted(email)))
            .andExpect(status().isOk())
            .andReturn();
    String accessToken =
        com.jayway.jsonpath.JsonPath.read(
            loginResult.getResponse().getContentAsString(), "$.accessToken");

    mockMvc
        .perform(get("/api/v1/accounts").param("access_token", accessToken))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/accounts").param("token", accessToken))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void administratorCanCreateAndReadCompanySettings() throws Exception {
    UUID actorId =
        insertUser("company-admin-" + UUID.randomUUID() + "@example.com", "password", true);
    mockMvc
        .perform(
            put("/api/v1/company")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                                                                                {
                                                                                                  "legalName": "Empresa Exemplo Ltda.",
                                                                                                  "displayName": "Empresa Exemplo",
                                                                                                  "currency": "BRL",
                                                                                                  "timezone": "America/Sao_Paulo",
                                                                                                  "contactEmail": "financeiro@example.com",
                                                                                                  "contactPhone": "+55 11 1234-5678",
                                                                                                  "contactAddress": "Sao Paulo, SP"
                                                                                                }
                                                                                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.legalName").value("Empresa Exemplo Ltda."))
        .andExpect(jsonPath("$.currency").value("BRL"))
        .andExpect(jsonPath("$.timezone").value("America/Sao_Paulo"));

    mockMvc
        .perform(
            get("/api/v1/company")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Empresa Exemplo"))
        .andExpect(jsonPath("$.contactEmail").value("financeiro@example.com"));
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND action = ?",
                Long.class,
                actorId,
                "COMPANY_SETTINGS_UPDATED"))
        .isEqualTo(1);
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void nonAdministratorCannotUpdateCompanySettings() throws Exception {
    mockMvc
        .perform(
            put("/api/v1/company")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                                                                                {
                                                                                                  "legalName": "Empresa Exemplo Ltda.",
                                                                                                  "displayName": "Empresa Exemplo",
                                                                                                  "currency": "BRL",
                                                                                                  "timezone": "America/Sao_Paulo"
                                                                                                }
                                                                                                """))
        .andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void customersCannotModifyAccountsOrManageUsers() throws Exception {
    UUID randomId = UUID.randomUUID();
    mockMvc
        .perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            put("/api/v1/accounts/" + randomId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                "/api/v1/accounts/" + randomId))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(post("/api/v1/users/" + randomId + "/activate"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(post("/api/v1/users/" + randomId + "/deactivate"))
        .andExpect(status().isForbidden());
  }

  @Test
  void customerAccountReadsAreLimitedToTheirOwnRecords() throws Exception {
    String password = "correct horse battery staple";
    UUID customerId = insertUser("customer-" + UUID.randomUUID() + "@example.com", password, true);
    UUID otherCustomerId =
        insertUser("customer-" + UUID.randomUUID() + "@example.com", password, true);
    UUID ownAccountId = insertAccount(customerId);
    UUID otherAccountId = insertAccount(otherCustomerId);
    String email =
        jdbcTemplate.queryForObject(
            "SELECT email FROM users WHERE id = ?", String.class, customerId);
    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                                                                                                {"email":"%s","password":"%s"}
                                                                                                """
                            .formatted(email, password)))
            .andExpect(status().isOk())
            .andReturn();
    String accessToken =
        com.jayway.jsonpath.JsonPath.read(
            loginResult.getResponse().getContentAsString(), "$.accessToken");

    mockMvc
        .perform(get("/api/v1/accounts").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].userId").value(customerId.toString()));
    mockMvc
        .perform(
            get("/api/v1/accounts/" + ownAccountId)
                .header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isOk());
    mockMvc
        .perform(
            get("/api/v1/accounts/" + otherAccountId)
                .header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isNotFound());
  }

  @Test
  void deactivationRevokesExistingTokensAndAdministratorCanReactivateUser() throws Exception {
    String email = "lifecycle-" + UUID.randomUUID() + "@example.com";
    String password = "correct horse battery staple";
    UUID userId = insertUser(email, password, true);
    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                                                                                                {"email":"%s","password":"%s"}
                                                                                                """
                            .formatted(email, password)))
            .andExpect(status().isOk())
            .andReturn();
    String loginBody = loginResult.getResponse().getContentAsString();
    String accessToken = com.jayway.jsonpath.JsonPath.read(loginBody, "$.accessToken");
    String refreshToken = com.jayway.jsonpath.JsonPath.read(loginBody, "$.refreshToken");

    mockMvc
        .perform(
            post("/api/v1/users/" + userId + "/deactivate")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(userId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(userId.toString()))
        .andExpect(jsonPath("$.active").value(false));
    mockMvc
        .perform(get("/api/v1/accounts").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/v1/users/" + userId + "/activate")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(userId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND action IN (?, ?)",
                Long.class,
                userId,
                "USER_DEACTIVATED",
                "USER_ACTIVATED"))
        .isEqualTo(2);
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                                                                                {"email":"%s","password":"%s"}
                                                                                                """
                        .formatted(email, password)))
        .andExpect(status().isOk());
  }

  @Test
  void loginUsesArgon2AndIssuesRotatingBearerTokens() throws Exception {
    String email = "login-" + UUID.randomUUID() + "@example.com";
    UUID userId = insertUser(email, "correct horse battery staple", true);

    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                                                                                                {"email":"%s","password":"correct horse battery staple"}
                                                                                                """
                            .formatted(email)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn").value(900))
            .andExpect(jsonPath("$.user.email").value(email))
            .andReturn();

    String loginBody = loginResult.getResponse().getContentAsString();
    String accessToken = com.jayway.jsonpath.JsonPath.read(loginBody, "$.accessToken");
    String refreshToken = com.jayway.jsonpath.JsonPath.read(loginBody, "$.refreshToken");

    assertThat(accessToken).isNotBlank();
    assertThat(refreshToken).isNotBlank();
    mockMvc
        .perform(get("/api/v1/accounts").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isOk());

    MvcResult refreshResult =
        mockMvc
            .perform(
                post("/api/v1/auth/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    String rotatedRefreshToken =
        com.jayway.jsonpath.JsonPath.read(
            refreshResult.getResponse().getContentAsString(), "$.refreshToken");
    assertThat(rotatedRefreshToken).isNotEqualTo(refreshToken);

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + rotatedRefreshToken + "\"}"))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + rotatedRefreshToken + "\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/accounts").header("Authorization", "Bearer " + accessToken))
        .andExpect(status().isUnauthorized());
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND action IN (?, ?)",
                Long.class,
                userId,
                "AUTH_LOGIN_SUCCEEDED",
                "AUTH_LOGOUT_SUCCEEDED"))
        .isEqualTo(2);
  }

  @Test
  void loginRejectsInvalidCredentialsWithoutRevealingWhetherEmailExists() throws Exception {
    String email = "login-" + UUID.randomUUID() + "@example.com";
    insertUser(email, "correct horse battery staple", true);
    long failedLoginsBefore =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_events WHERE action = ?", Long.class, "AUTH_LOGIN_FAILED");

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"incorrect\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"unknown-"
                        + UUID.randomUUID()
                        + "@example.com\",\"password\":\"incorrect\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE action = ?",
                Long.class,
                "AUTH_LOGIN_FAILED"))
        .isEqualTo(failedLoginsBefore + 2);
  }

  @Test
  void inactiveUsersCannotLogin() throws Exception {
    String email = "inactive-" + UUID.randomUUID() + "@example.com";
    insertUser(email, "correct horse battery staple", false);

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"" + email + "\",\"password\":\"correct horse battery staple\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "ADMINISTRATOR")
  void customerCreationRejectsInvalidCpf() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "colaborador": "Maria Silva",
                      "numeroContato": "(11) 99999-8888",
                      "cpf": "123.456.789-00",
                      "rg": "12.345.678-9",
                      "emailGoogleDrive": "maria@gmail.com",
                      "cep": "12345-678",
                      "rua": "Rua A",
                      "numeroEndereco": "10",
                      "bairro": "Centro",
                      "cidade": "São Paulo",
                      "uf": "SP"
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.validationErrors.cpf").value("CPF must be valid"));
  }

  @Test
  void administratorCanCreateViewUpdateSearchAndDeactivateCustomer() throws Exception {
    UUID actorId =
        insertUser("customer-admin-" + UUID.randomUUID() + "@example.com", "password", true);
    String cpf = "52998224725";

    MvcResult createResult =
        mockMvc
            .perform(
                post("/api/v1/customers")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "colaborador": "Cliente Teste Ltda",
                          "numeroContato": "+55 (11) 3333-4444",
                          "cpf": "%s",
                          "rg": "12.345.678-9",
                          "emailGoogleDrive": "contato@gmail.com",
                          "cep": "01310-100",
                          "rua": "Av. Paulista",
                          "numeroEndereco": "1000",
                          "complemento": "Conjunto 1",
                          "bairro": "Bela Vista",
                          "cidade": "São Paulo",
                          "uf": "SP",
                          "ctf": "CTF-123"
                        }
                        """
                            .formatted(cpf)))
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.colaborador").value("Cliente Teste Ltda"))
            .andExpect(jsonPath("$.cpf").value(cpf))
            .andExpect(jsonPath("$.active").value(true))
            .andReturn();

    String customerId =
        com.jayway.jsonpath.JsonPath.read(createResult.getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(
            get("/api/v1/customers/" + customerId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(customerId))
        .andExpect(jsonPath("$.emailGoogleDrive").value("contato@gmail.com"))
        .andExpect(jsonPath("$.cep").value("01310-100"))
        .andExpect(jsonPath("$.complemento").value("Conjunto 1"));

    mockMvc
        .perform(
            put("/api/v1/customers/" + customerId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "colaborador": "Cliente Teste Atualizado Ltda",
                      "numeroContato": "+55 (11) 3333-5555",
                      "cpf": "%s",
                      "rg": "MG-1234567",
                      "emailGoogleDrive": "financeiro@gmail.com",
                      "cep": "01310-200",
                      "rua": "Rua Augusta",
                      "numeroEndereco": "500",
                      "bairro": "Consolação",
                      "cidade": "São Paulo",
                      "uf": "SP"
                    }
                    """
                        .formatted(cpf)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.colaborador").value("Cliente Teste Atualizado Ltda"))
        .andExpect(jsonPath("$.emailGoogleDrive").value("financeiro@gmail.com"))
        .andExpect(jsonPath("$.cep").value("01310-200"));

    mockMvc
        .perform(
            get("/api/v1/customers")
                .param("search", cpf)
                .param("active", "true")
                .param("sort", "colaborador,asc")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(customerId));

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                    "/api/v1/customers/" + customerId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(customerId))
        .andExpect(jsonPath("$.active").value(false));

    mockMvc
        .perform(
            get("/api/v1/customers")
                .param("search", cpf)
                .param("active", "false")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].active").value(false));

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND resource_type = 'CUSTOMER' AND action IN ('CUSTOMER_CREATED', 'CUSTOMER_UPDATED', 'CUSTOMER_DEACTIVATED')",
                Long.class,
                actorId))
        .isEqualTo(3);
  }

  @Test
  void superuserCanAccessPrivilegedEndpoints() throws Exception {
    UUID superuserId =
        insertUser("superuser-" + UUID.randomUUID() + "@example.com", "password", true);
    UUID userToActivate =
        insertUser("inactive-" + UUID.randomUUID() + "@example.com", "password", false);

    mockMvc
        .perform(
            get("/api/v1/customers")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(superuserId.toString())
                        .roles("SUPERUSER")))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            put("/api/v1/company")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(superuserId.toString())
                        .roles("SUPERUSER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "legalName": "Empresa Exemplo Ltda.",
                      "displayName": "Empresa Exemplo",
                      "currency": "BRL",
                      "timezone": "America/Sao_Paulo"
                    }
                    """))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/v1/users/" + userToActivate + "/activate")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(superuserId.toString())
                        .roles("SUPERUSER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void backendAuthorizationRejectsCustomerRequestsEvenWhenUiRouteIsVisible() throws Exception {
    mockMvc.perform(get("/api/v1/customers")).andExpect(status().isForbidden());
    mockMvc
        .perform(
            post("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Forbidden\"}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void administratorCanCreateViewUpdateSearchAndDeactivateSupplier() throws Exception {
    UUID actorId =
        insertUser("supplier-admin-" + UUID.randomUUID() + "@example.com", "password", true);
    String taxDocument = "11.222.333/0001-81";

    MvcResult createResult =
        mockMvc
            .perform(
                post("/api/v1/suppliers")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "legalName": "Fornecedor Teste Ltda.",
                          "tradeName": "Fornecedor Alpha",
                          "taxDocument": "%s",
                          "contactName": "Joana Silva",
                          "email": "compras@example.com",
                          "phone": "(11) 99999-8888",
                          "cep": "01310100",
                          "street": "Av. Paulista",
                          "addressNumber": "1000",
                          "complement": "Conjunto 2",
                          "neighborhood": "Bela Vista",
                          "city": "São Paulo",
                          "state": "sp",
                          "notes": "Entrega em horário comercial"
                        }
                        """
                            .formatted(taxDocument)))
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.legalName").value("Fornecedor Teste Ltda."))
            .andExpect(jsonPath("$.taxDocument").value("11222333000181"))
            .andExpect(jsonPath("$.cep").value("01310-100"))
            .andExpect(jsonPath("$.state").value("SP"))
            .andExpect(jsonPath("$.active").value(true))
            .andReturn();

    String supplierId =
        com.jayway.jsonpath.JsonPath.read(createResult.getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(
            get("/api/v1/suppliers/" + supplierId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tradeName").value("Fornecedor Alpha"))
        .andExpect(jsonPath("$.addressNumber").value("1000"))
        .andExpect(jsonPath("$.complement").value("Conjunto 2"));

    mockMvc
        .perform(
            put("/api/v1/suppliers/" + supplierId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "legalName": "Fornecedor Atualizado Ltda.",
                      "tradeName": "Fornecedor Alpha",
                      "taxDocument": "11222333000181"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.legalName").value("Fornecedor Atualizado Ltda."));

    mockMvc
        .perform(
            get("/api/v1/suppliers")
                .param("search", "Fornecedor Atualizado")
                .param("active", "true")
                .param("sort", "legalName,asc")
                .param("page", "0")
                .param("size", "5")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.size").value(5))
        .andExpect(jsonPath("$.content[0].id").value(supplierId));

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                    "/api/v1/suppliers/" + supplierId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mockMvc
        .perform(
            get("/api/v1/suppliers")
                .param("search", "Fornecedor Atualizado")
                .param("active", "false")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].active").value(false));

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND resource_type = 'SUPPLIER' AND action IN ('SUPPLIER_CREATED', 'SUPPLIER_UPDATED', 'SUPPLIER_DEACTIVATED')",
                Long.class,
                actorId))
        .isEqualTo(3);
  }

  @Test
  @WithMockUser(roles = "ADMINISTRATOR")
  void supplierCreationRejectsInvalidTaxDocument() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "legalName": "Fornecedor Inválido",
                      "taxDocument": "11.222.333/0001-80"
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.validationErrors.taxDocument")
                .value("Tax document must be a valid CPF or CNPJ"));
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void customersCannotAccessSupplierEndpoints() throws Exception {
    mockMvc.perform(get("/api/v1/suppliers")).andExpect(status().isForbidden());
    mockMvc
        .perform(
            post("/api/v1/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"legalName\":\"Forbidden\"}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void administratorCanManageCatalogAndInventoryWithExactDecimalValues() throws Exception {
    UUID actorId =
        insertUser("product-admin-" + UUID.randomUUID() + "@example.com", "password", true);

    MvcResult createResult =
        mockMvc
            .perform(
                post("/api/v1/products")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "kind": "PRODUCT",
                          "code": "0001",
                          "description": "  Original invoice description  ",
                          "ncm": "00012345",
                          "cstCsosn": "010",
                          "cfop": "5102",
                          "unit": "UN",
                          "quantity": "1.2500",
                          "unitPrice": "0.1000"
                        }
                        """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.kind").value("PRODUCT"))
            .andExpect(jsonPath("$.code").value("0001"))
            .andExpect(jsonPath("$.description").value("  Original invoice description  "))
            .andExpect(jsonPath("$.ncm").value("00012345"))
            .andExpect(jsonPath("$.quantity").value("1.2500"))
            .andExpect(jsonPath("$.unitPrice").value("0.1000"))
            .andReturn();

    String productId =
        com.jayway.jsonpath.JsonPath.read(createResult.getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(
            get("/api/v1/products/" + productId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.description").value("  Original invoice description  "))
        .andExpect(jsonPath("$.quantity").value("1.2500"));

    mockMvc
        .perform(
            get("/api/v1/products")
                .param("search", "0001")
                .param("kind", "PRODUCT")
                .param("active", "true")
                .param("page", "0")
                .param("size", "5")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(productId));

    mockMvc
        .perform(
            post("/api/v1/products/" + productId + "/movements")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantityDelta\":\"-0.2500\",\"reason\":\"Count correction\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.quantityDelta").value("-0.2500"))
        .andExpect(jsonPath("$.reason").value("Count correction"));

    mockMvc
        .perform(
            get("/api/v1/products/" + productId + "/movements")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));

    mockMvc
        .perform(
            get("/api/v1/products/" + productId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value("1.0000"));

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                    "/api/v1/products/" + productId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mockMvc
        .perform(
            get("/api/v1/products/" + productId + "/movements")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND action = 'INVENTORY_MOVEMENT_CREATED'",
                Long.class,
                actorId))
        .isEqualTo(2);
  }

  @Test
  void administratorCanBatchImportProductAndServiceInvoiceLinesAndPreserveHistoryOnDeactivation()
      throws Exception {
    UUID actorId =
        insertUser("invoice-admin-" + UUID.randomUUID() + "@example.com", "password", true);

    MvcResult importResult =
        mockMvc
            .perform(
                post("/api/v1/products/invoice-lines")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "items": [
                            {
                              "kind": "PRODUCT",
                              "code": "0010",
                              "description": "  NF-e Item 01: Switch 24 portas  ",
                              "ncm": "08517623",
                              "cstCsosn": "000",
                              "cfop": "5102",
                              "unit": "UN",
                              "quantity": "2.0000",
                              "unitPrice": "850.0000",
                              "totalPrice": "1650.0000",
                              "discount": "50.0000",
                              "icmsBase": "1650.0000",
                              "icmsValue": "297.0000",
                              "ipiValue": "82.5000"
                            },
                            {
                              "kind": "SERVICE",
                              "code": "0020",
                              "description": "  NFS-e Item 02: Configuração de rede  ",
                              "unit": "HR",
                              "quantity": "3.5000",
                              "unitPrice": "180.0000",
                              "totalPrice": "600.0000",
                              "discount": "30.0000",
                              "issqnBase": "600.0000",
                              "issqnValue": "30.0000"
                            }
                          ]
                        }
                        """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].kind").value("PRODUCT"))
            .andExpect(jsonPath("$[0].code").value("0010"))
            .andExpect(jsonPath("$[0].description").value("  NF-e Item 01: Switch 24 portas  "))
            .andExpect(jsonPath("$[0].ncm").value("08517623"))
            .andExpect(jsonPath("$[0].quantity").value("2.0000"))
            .andExpect(jsonPath("$[0].issqnBase").isEmpty())
            .andExpect(jsonPath("$[1].kind").value("SERVICE"))
            .andExpect(jsonPath("$[1].code").value("0020"))
            .andExpect(
                jsonPath("$[1].description").value("  NFS-e Item 02: Configuração de rede  "))
            .andExpect(jsonPath("$[1].quantity").value("3.5000"))
            .andExpect(jsonPath("$[1].issqnBase").value("600.0000"))
            .andExpect(jsonPath("$[1].issqnValue").value("30.0000"))
            .andExpect(jsonPath("$[1].ncm").isEmpty())
            .andReturn();

    String serviceProductId =
        com.jayway.jsonpath.JsonPath.read(
            importResult.getResponse().getContentAsString(), "$[1].productId");

    mockMvc
        .perform(
            get("/api/v1/products/" + serviceProductId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("SERVICE"))
        .andExpect(jsonPath("$.description").value("  NFS-e Item 02: Configuração de rede  "))
        .andExpect(jsonPath("$.quantity").isEmpty());

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                    "/api/v1/products/" + serviceProductId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mockMvc
        .perform(
            get("/api/v1/products/" + serviceProductId + "/invoice-lines")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].quantity").value("3.5000"))
        .andExpect(
            jsonPath("$.content[0].description").value("  NFS-e Item 02: Configuração de rede  "));
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void customersCannotAccessProductOrInventoryEndpoints() throws Exception {
    mockMvc.perform(get("/api/v1/products")).andExpect(status().isForbidden());
    mockMvc
        .perform(
            post("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"PRODUCT\",\"description\":\"Forbidden\"}"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            post("/api/v1/products/invoice-lines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[{\"kind\":\"SERVICE\",\"description\":\"Forbidden\"}]}"))
        .andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void customersCannotAccessSalesOrReceivablesEndpoints() throws Exception {
    mockMvc.perform(get("/api/v1/sales")).andExpect(status().isForbidden());
    mockMvc
        .perform(post("/api/v1/sales").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/finance/receivables")).andExpect(status().isForbidden());
  }

  @Test
  void administratorCanCreateSaleGenerateReceivablesRecordPartialPaymentsWriteOffAndCancel()
      throws Exception {
    UUID actorId =
        insertUser("sales-admin-" + UUID.randomUUID() + "@example.com", "password", true);

    MvcResult customerResult =
        mockMvc
            .perform(
                post("/api/v1/customers")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "colaborador": "Cliente Venda Fase 5",
                          "numeroContato": "(11) 99999-1111",
                          "cpf": "11144477735",
                          "rg": "12.345.678-1",
                          "emailGoogleDrive": "venda.fase5@gmail.com",
                          "cep": "01310-100",
                          "rua": "Av. Paulista",
                          "numeroEndereco": "100",
                          "bairro": "Bela Vista",
                          "cidade": "São Paulo",
                          "uf": "SP"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn();
    String customerId =
        com.jayway.jsonpath.JsonPath.read(
            customerResult.getResponse().getContentAsString(), "$.id");

    MvcResult productResult =
        mockMvc
            .perform(
                post("/api/v1/products")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "kind": "PRODUCT",
                          "code": "PRD-F5-01",
                          "description": "Notebook Corporativo",
                          "unit": "UN",
                          "quantity": "5.0000",
                          "unitPrice": "1000.0000"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn();
    String productId =
        com.jayway.jsonpath.JsonPath.read(productResult.getResponse().getContentAsString(), "$.id");

    // 1. Invalid sale (insufficient stock: 10 > 5) fails atomically and leaves no partial sale or
    // receivable
    long salesCountBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sales", Long.class);
    long receivablesCountBefore =
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accounts_receivable", Long.class);

    mockMvc
        .perform(
            post("/api/v1/sales")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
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
                          "quantity": "10.0000",
                          "unitPrice": "1000.0000"
                        }
                      ],
                      "installmentCount": 2,
                      "firstDueDate": "2026-12-10"
                    }
                    """
                        .formatted(customerId, productId)))
        .andExpect(status().isUnprocessableEntity());

    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sales", Long.class))
        .isEqualTo(salesCountBefore);
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accounts_receivable", Long.class))
        .isEqualTo(receivablesCountBefore);

    // 2. Valid confirmed sale with 2 units * 1000 = 2000, item discount 100, sale discount 50,
    // additional charges 150 => total 2000.00 in 2 installments
    MvcResult saleResult =
        mockMvc
            .perform(
                post("/api/v1/sales")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                            .roles("ADMINISTRATOR"))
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
                              "unitPrice": "1000.0000",
                              "discount": "100.00"
                            }
                          ],
                          "saleDiscount": "50.00",
                          "additionalCharges": "150.00",
                          "notes": "Venda parcelada em 2x",
                          "installmentCount": 2,
                          "firstDueDate": "2026-12-10",
                          "installmentIntervalDays": 30
                        }
                        """
                            .formatted(customerId, productId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.subtotalAmount").value("2000.00"))
            .andExpect(jsonPath("$.itemDiscountTotal").value("100.00"))
            .andExpect(jsonPath("$.saleDiscount").value("50.00"))
            .andExpect(jsonPath("$.additionalCharges").value("150.00"))
            .andExpect(jsonPath("$.totalAmount").value("2000.00"))
            .andExpect(jsonPath("$.outstandingAmount").value("2000.00"))
            .andExpect(jsonPath("$.receivables.length()").value(2))
            .andExpect(jsonPath("$.receivables[0].originalAmount").value("1000.00"))
            .andExpect(jsonPath("$.receivables[0].status").value("OPEN"))
            .andExpect(jsonPath("$.receivables[1].originalAmount").value("1000.00"))
            .andExpect(jsonPath("$.receivables[1].status").value("OPEN"))
            .andReturn();

    String saleBody = saleResult.getResponse().getContentAsString();
    String saleId = com.jayway.jsonpath.JsonPath.read(saleBody, "$.id");
    String firstReceivableId = com.jayway.jsonpath.JsonPath.read(saleBody, "$.receivables[0].id");
    String secondReceivableId = com.jayway.jsonpath.JsonPath.read(saleBody, "$.receivables[1].id");

    // Verify product stock was decremented atomically from 5.0000 to 3.0000
    mockMvc
        .perform(
            get("/api/v1/products/" + productId)
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value("3.0000"));

    // 3. Record partial payment of 400.00 against first receivable
    mockMvc
        .perform(
            post("/api/v1/sales/" + saleId + "/payments")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "receivableId": "%s",
                      "amount": "400.00",
                      "paymentDate": "2026-11-26",
                      "method": "PIX",
                      "reference": "PIX-PARCIAL-1"
                    }
                    """
                        .formatted(firstReceivableId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.allocatedAmount").value("400.00"))
        .andExpect(jsonPath("$.outstandingAmount").value("1600.00"))
        .andExpect(jsonPath("$.receivables[0].status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.receivables[0].outstandingAmount").value("600.00"))
        .andExpect(jsonPath("$.receivables[0].paymentHistory.length()").value(1));

    // 4. Record remaining 600.00 against first receivable -> first receivable becomes PAID
    mockMvc
        .perform(
            post("/api/v1/finance/receivables/" + firstReceivableId + "/payments")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": "600.00",
                      "paymentDate": "2026-11-26",
                      "method": "BANK_TRANSFER",
                      "reference": "TED-FINAL-1"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PAID"))
        .andExpect(jsonPath("$.allocatedAmount").value("1000.00"))
        .andExpect(jsonPath("$.outstandingAmount").value("0.00"))
        .andExpect(jsonPath("$.paymentHistory.length()").value(2));

    // 5. Prevent invalid transition: cannot cancel a PAID receivable
    mockMvc
        .perform(
            post("/api/v1/finance/receivables/" + firstReceivableId + "/cancel")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Tentativa inválida\"}"))
        .andExpect(status().isUnprocessableEntity());

    // 6. Write off second receivable
    mockMvc
        .perform(
            post("/api/v1/finance/receivables/" + secondReceivableId + "/write-off")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(actorId.toString())
                        .roles("ADMINISTRATOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Baixa por incobrabilidade acordada\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WRITTEN_OFF"))
        .andExpect(jsonPath("$.outstandingAmount").value("0.00"))
        .andExpect(jsonPath("$.writeOff.isWriteOff").value(true))
        .andExpect(jsonPath("$.writeOff.amount").value("1000.00"));
  }

  private UUID insertUser(String email, String password, boolean active) {
    UUID id = UUID.randomUUID();
    jdbcTemplate.update(
        """
                                                INSERT INTO users (id, full_name, email, password_hash, is_active)
                                                VALUES (?, ?, ?, ?, ?)
                                                """,
        id,
        "Test User",
        email,
        passwordEncoder.encode(password),
        active);
    jdbcTemplate.update(
        """
                                                INSERT INTO user_roles (user_id, role_id)
                                                SELECT ?, id FROM roles WHERE name = 'CUSTOMER'
                                                """,
        id);
    return id;
  }

  private UUID insertAccount(UUID userId) {
    UUID id = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO accounts (id, user_id, account_number, balance) VALUES (?, ?, ?, ?)",
        id,
        userId,
        "ACC-" + UUID.randomUUID(),
        BigDecimal.ZERO);
    return id;
  }
}
