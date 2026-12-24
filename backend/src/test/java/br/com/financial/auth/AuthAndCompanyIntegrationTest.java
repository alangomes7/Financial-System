package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.ChangePasswordRequest;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.auth.dto.UpdateOwnCredentialsRequest;
import br.com.financial.company.dto.CompanyAddressDto;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.company.dto.ResetCompanyCredentialsRequest;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.config.AdminBootstrapConfig;
import br.com.financial.config.AdminBootstrapProperties;
import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class AuthAndCompanyIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldAuthenticateAdminAndManageCompanyLifecycle() throws Exception {
    seedSystemAdmin("admin@financial.com", "AdminPass123!", true);
    seedSystemAdmin("disabled-admin@financial.com", "AdminPass123!", false);

    // Wrong password -> 401
    mockMvc
        .perform(
            post("/api/admin/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("admin@financial.com", "WrongPass"))))
        .andExpect(status().isUnauthorized());

    // Disabled admin -> 403
    mockMvc
        .perform(
            post("/api/admin/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("disabled-admin@financial.com", "AdminPass123!"))))
        .andExpect(status().isForbidden());

    // Valid admin login -> 200
    MvcResult adminLoginResult =
        mockMvc
            .perform(
                post("/api/admin/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("ADMIN@financial.com", "AdminPass123!"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountType").value("SYSTEM_ADMIN"))
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andReturn();

    AuthTokenResponse adminTokens =
        objectMapper.readValue(
            adminLoginResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    // Access token rejected on refresh endpoint
    mockMvc
        .perform(
            post("/api/admin/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(adminTokens.accessToken()))))
        .andExpect(status().isUnauthorized());

    // Refresh token rejected as Bearer auth on protected endpoint
    mockMvc
        .perform(
            get("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.refreshToken()))
        .andExpect(status().isUnauthorized());

    // Admin refresh -> 200
    mockMvc
        .perform(
            post("/api/admin/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(adminTokens.refreshToken()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty());

    // Invalid tax identifier -> 400
    CreateCompanyRequest invalidTaxReq =
        new CreateCompanyRequest(
            "11.222.333/0001-00",
            "Bad Tax Co",
            "contact@badtax.com",
            null,
            null,
            "owner@badtax.com",
            "SecretPass123!");
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidTaxReq)))
        .andExpect(status().isBadRequest());

    // Admin creates Company A with formatted CNPJ -> normalized in DB & response
    CreateCompanyRequest createCompanyReq =
        new CreateCompanyRequest(
            "11.222.333/0001-81",
            "Alpha Tech Ltda",
            "contato@alphatech.com",
            "11999990000",
            new CompanyAddressDto(
                "01001-000", "Praça da Sé", "100", "Sala 1", "Sé", "São Paulo", "sp"),
            "owner@alphatech.com",
            "CompanyPass123!");

    MvcResult createdResult =
        mockMvc
            .perform(
                post("/api/admin/companies")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createCompanyReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.taxIdentifier").value("11222333000181"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.address.postalCode").value("01001000"))
            .andExpect(jsonPath("$.address.state").value("SP"))
            .andReturn();

    CompanyResponse companyA =
        objectMapper.readValue(
            createdResult.getResponse().getContentAsString(), CompanyResponse.class);

    // Duplicate tax identifier -> 409
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "11222333000181",
                            "Duplicate Tax",
                            "dup@tax.com",
                            null,
                            null,
                            "unique@tax.com",
                            "CompanyPass123!"))))
        .andExpect(status().isConflict());

    // Duplicate account email -> 409
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "52998224725",
                            "Duplicate Email Co",
                            "dup@email.com",
                            null,
                            null,
                            "OWNER@alphatech.com",
                            "CompanyPass123!"))))
        .andExpect(status().isConflict());

    // List & filter companies
    mockMvc
        .perform(
            get("/api/admin/companies")
                .param("status", "ACTIVE")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(companyA.id().toString()));

    mockMvc
        .perform(
            get("/api/admin/companies")
                .param("status", "INACTIVE")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    // Get by ID (200 & 404)
    mockMvc
        .perform(
            get("/api/admin/companies/{id}", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Alpha Tech Ltda"));

    mockMvc
        .perform(
            get("/api/admin/companies/{id}", UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Update company
    mockMvc
        .perform(
            put("/api/admin/companies/{id}", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            "11222333000181",
                            "Alpha Tech Updated",
                            "new@alphatech.com",
                            "11988887777",
                            null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Alpha Tech Updated"))
        .andExpect(jsonPath("$.email").value("new@alphatech.com"));

    // Company A login -> 200 and lastLoginAt recorded
    MvcResult companyLoginResult =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("owner@alphatech.com", "CompanyPass123!"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"))
            .andExpect(jsonPath("$.companyId").value(companyA.id().toString()))
            .andReturn();

    AuthTokenResponse companyTokens =
        objectMapper.readValue(
            companyLoginResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    assertThat(companyAccountRepository.findByCompanyId(companyA.id()).orElseThrow().getLastLoginAt())
        .isNotNull();

    // Company refresh -> 200
    mockMvc
        .perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(companyTokens.refreshToken()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.companyId").value(companyA.id().toString()));

    // GET /api/auth/me and GET /api/company/me
    mockMvc
        .perform(
            get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.companyId").value(companyA.id().toString()))
        .andExpect(jsonPath("$.email").value("owner@alphatech.com"));

    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyA.id().toString()))
        .andExpect(jsonPath("$.name").value("Alpha Tech Updated"));

    // Deactivate company -> existing access token immediately rejected (401), login & refresh blocked (403)
    mockMvc
        .perform(
            post("/api/admin/companies/{id}/deactivate", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("INACTIVE"))
        .andExpect(jsonPath("$.accountEnabled").value(false));

    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken()))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("owner@alphatech.com", "CompanyPass123!"))))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(companyTokens.refreshToken()))))
        .andExpect(status().isForbidden());

    // Re-activate company -> login & access restored
    mockMvc
        .perform(
            post("/api/admin/companies/{id}/activate", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.accountEnabled").value(true));

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("owner@alphatech.com", "CompanyPass123!"))))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyA.id().toString()));
  }

  @Test
  void shouldAuthenticateAdminViaUnifiedLoginAndRejectCrossActorEmailCollision() throws Exception {
    var enabledAdmin = seedSystemAdmin("unified-admin@financial.com", "AdminPass123!", true);
    assertThat(enabledAdmin.getLastLoginAt()).isNull();
    seedSystemAdmin("unified-disabled@financial.com", "AdminPass123!", false);

    // Wrong password via unified /api/auth/login -> 401
    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("unified-admin@financial.com", "WrongPass"))))
        .andExpect(status().isUnauthorized());

    // Disabled admin via unified /api/auth/login -> 403
    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("unified-disabled@financial.com", "AdminPass123!"))))
        .andExpect(status().isForbidden());

    // Enabled admin via unified /api/auth/login -> 200 with SYSTEM_ADMIN & null companyId
    MvcResult unifiedAdminResult =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("UNIFIED-ADMIN@financial.com", "AdminPass123!"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountType").value("SYSTEM_ADMIN"))
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andReturn();

    AuthTokenResponse unifiedTokens =
        objectMapper.readValue(
            unifiedAdminResult.getResponse().getContentAsString(), AuthTokenResponse.class);
    assertThat(unifiedTokens.companyId()).isNull();
    assertThat(
            systemAdminRepository
                .findById(enabledAdmin.getId())
                .orElseThrow()
                .getLastLoginAt())
        .isNotNull();

    // Creating a company whose accountEmail matches an existing SystemAdmin email -> 409 Conflict
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + unifiedTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "52998224725",
                            "Collision Co",
                            "contact@collision.com",
                            null,
                            null,
                            "UNIFIED-ADMIN@financial.com",
                            "CompanyPass123!"))))
        .andExpect(status().isConflict());
  }

  @Test
  void shouldEnforceAdminAuthOnChangePasswordAndPreserveChangedPasswordAcrossRebootstrap()
      throws Exception {
    String email = "superuser@example.com";
    String initialPassword = "TempPassword123!";
    String updatedPassword = "StrongNewPassword456!";

    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setName("Platform Super User");
    props.setEmail(email);
    props.setPassword(initialPassword);

    AdminBootstrapConfig bootstrapConfig =
        new AdminBootstrapConfig(
            props, systemAdminRepository, companyAccountRepository, passwordEncoder);
    bootstrapConfig.bootstrapSystemAdmin().run(new DefaultApplicationArguments());

    // Re-running bootstrap immediately is idempotent and does not duplicate
    bootstrapConfig.bootstrapSystemAdmin().run(new DefaultApplicationArguments());
    assertThat(systemAdminRepository.findAll())
        .filteredOn(a -> a.getEmail().equalsIgnoreCase(email))
        .hasSize(1);

    var seededAdmin = systemAdminRepository.findByEmailIgnoreCase(email).orElseThrow();
    assertThat(seededAdmin.getPasswordHash()).isNotEqualTo(initialPassword);
    assertThat(passwordEncoder.matches(initialPassword, seededAdmin.getPasswordHash())).isTrue();

    // Unauthenticated requests to admin endpoints must be rejected (401)
    mockMvc.perform(get("/api/admin/companies")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            post("/api/admin/auth/change-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest(initialPassword, updatedPassword))))
        .andExpect(status().isUnauthorized());

    // Sign in as Super User -> response must never expose password or passwordHash
    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/admin/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(new LoginRequest(email, initialPassword))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountType").value("SYSTEM_ADMIN"))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andReturn();

    AuthTokenResponse adminTokens =
        objectMapper.readValue(
            loginResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    // Company account cannot call admin change-password endpoint (403)
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "11222333000181",
                            "Tenant Co",
                            "tenant@example.com",
                            null,
                            null,
                            "tenant-owner@example.com",
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());

    MvcResult companyLoginResult =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("tenant-owner@example.com", "CompanyPass123!"))))
            .andExpect(status().isOk())
            .andReturn();
    AuthTokenResponse companyTokens =
        objectMapper.readValue(
            companyLoginResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    mockMvc
        .perform(
            post("/api/admin/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest("CompanyPass123!", updatedPassword))))
        .andExpect(status().isForbidden());

    // Wrong current password -> 400 (does not log out active session)
    mockMvc
        .perform(
            post("/api/admin/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest("WrongCurrent1!", updatedPassword))))
        .andExpect(status().isBadRequest());

    // Reusing current password -> 400
    mockMvc
        .perform(
            post("/api/admin/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest(initialPassword, initialPassword))))
        .andExpect(status().isBadRequest());

    // Too-short new password -> 400
    mockMvc
        .perform(
            post("/api/admin/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest(initialPassword, "short"))))
        .andExpect(status().isBadRequest());

    // Valid password change -> 204 No Content with empty body
    mockMvc
        .perform(
            post("/api/admin/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest(initialPassword, updatedPassword))))
        .andExpect(status().isNoContent());

    // Re-running bootstrap after password change MUST NOT overwrite the updated password
    bootstrapConfig.bootstrapSystemAdmin().run(new DefaultApplicationArguments());

    // Old password rejected (401), new password accepted (200)
    mockMvc
        .perform(
            post("/api/admin/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(new LoginRequest(email, initialPassword))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/admin/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(new LoginRequest(email, updatedPassword))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("SYSTEM_ADMIN"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
  }

  @Test
  void shouldAllowAdminToResetCompanyLoginEmailAndPassword() throws Exception {
    seedSystemAdmin("ops-admin@example.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new LoginRequest("ops-admin@example.com", "AdminPass123!"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            AuthTokenResponse.class);

    CompanyResponse companyA =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/admin/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCompanyRequest(
                                    "11222333000181",
                                    "Company A",
                                    "contact-a@example.com",
                                    null,
                                    null,
                                    "owner-a@example.com",
                                    "InitialPass123!"))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CompanyResponse.class);

    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "52998224725",
                            "Company B",
                            "contact-b@example.com",
                            null,
                            null,
                            "owner-b@example.com",
                            "OtherPass123!"))))
        .andExpect(status().isCreated());

    AuthTokenResponse companyATokens =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new LoginRequest("owner-a@example.com", "InitialPass123!"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            AuthTokenResponse.class);

    // Unauthenticated -> 401
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest("new-a@example.com", null))))
        .andExpect(status().isUnauthorized());

    // Company account -> 403
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest("new-a@example.com", null))))
        .andExpect(status().isForbidden());

    // Email collision with another company -> 409
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest("OWNER-B@example.com", null))))
        .andExpect(status().isConflict());

    // Email collision with system admin -> 409
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest("OPS-ADMIN@example.com", null))))
        .andExpect(status().isConflict());

    // Short password -> 400
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest("owner-a@example.com", "short"))))
        .andExpect(status().isBadRequest());

    // Reset email only (keeps existing password) -> 200
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest("  NEW-OWNER-A@example.com ", null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountEmail").value("new-owner-a@example.com"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("owner-a@example.com", "InitialPass123!"))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("new-owner-a@example.com", "InitialPass123!"))))
        .andExpect(status().isOk());

    // Reset both email and password -> 200
    mockMvc
        .perform(
            put("/api/admin/companies/{id}/credentials", companyA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ResetCompanyCredentialsRequest(
                            "final-owner-a@example.com", "ResetPass456!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountEmail").value("final-owner-a@example.com"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("final-owner-a@example.com", "InitialPass123!"))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("final-owner-a@example.com", "ResetPass456!"))))
        .andExpect(status().isOk());
  }

  @Test
  void shouldAllowCompanyAndAdminToUpdateTheirOwnLoginEmailAndPassword() throws Exception {
    seedSystemAdmin("self-admin@example.com", "AdminInit123!", true);

    AuthTokenResponse adminTokens =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new LoginRequest("self-admin@example.com", "AdminInit123!"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            AuthTokenResponse.class);

    CompanyResponse companyA =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/admin/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCompanyRequest(
                                    "11222333000181",
                                    "Self Update Co",
                                    "contact-self@example.com",
                                    null,
                                    null,
                                    "self-company@example.com",
                                    "CompanyInit123!"))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CompanyResponse.class);

    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "52998224725",
                            "Other Co",
                            "other@example.com",
                            null,
                            null,
                            "other-company@example.com",
                            "OtherInit123!"))))
        .andExpect(status().isCreated());

    AuthTokenResponse companyTokens =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new LoginRequest("self-company@example.com", "CompanyInit123!"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            AuthTokenResponse.class);

    // 1. Unauthenticated -> 401
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "updated-company@example.com", "CompanyInit123!", null))))
        .andExpect(status().isUnauthorized());

    // 2. Company self-update: wrong current password -> 400
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "updated-company@example.com", "WrongPass!", null))))
        .andExpect(status().isBadRequest());

    // 3. Company self-update: collision with another company or admin -> 409
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "OTHER-COMPANY@example.com", "CompanyInit123!", null))))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "SELF-ADMIN@example.com", "CompanyInit123!", null))))
        .andExpect(status().isConflict());

    // 4. Company self-update: change email only (keeping password) -> 200
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "  UPDATED-COMPANY@example.com  ", "CompanyInit123!", null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"))
        .andExpect(jsonPath("$.companyId").value(companyA.id().toString()))
        .andExpect(jsonPath("$.email").value("updated-company@example.com"));

    // Existing token continues working and reflects updated email on /api/auth/me & /api/company/me
    mockMvc
        .perform(
            get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("updated-company@example.com"));

    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountEmail").value("updated-company@example.com"));

    // 5. Company self-update: change both email and password -> 200
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "final-company@example.com",
                            "CompanyInit123!",
                            "CompanyNewPass789!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("final-company@example.com"));

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("updated-company@example.com", "CompanyInit123!"))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("final-company@example.com", "CompanyNewPass789!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"));

    // 5b. Company self-update via /api/company/me/credentials endpoint -> 200
    mockMvc
        .perform(
            put("/api/company/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "company-endpoint@example.com",
                            "CompanyNewPass789!",
                            "CompanyEndpointPass999!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"))
        .andExpect(jsonPath("$.email").value("company-endpoint@example.com"));

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest(
                            "company-endpoint@example.com", "CompanyEndpointPass999!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"));

    // 6. Admin self-update: collision with company email rejected -> 409
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "COMPANY-ENDPOINT@example.com", "AdminInit123!", null))))
        .andExpect(status().isConflict());

    // 7. Admin self-update: update own email and password -> 200
    mockMvc
        .perform(
            put("/api/auth/me/credentials")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateOwnCredentialsRequest(
                            "  NEW-ADMIN@example.com ", "AdminInit123!", "AdminNewPass789!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("SYSTEM_ADMIN"))
        .andExpect(jsonPath("$.email").value("new-admin@example.com"));

    mockMvc
        .perform(
            get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("new-admin@example.com"));

    // Re-running admin bootstrap after admin changed email must NOT recreate old default admin
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setName("Platform Super User");
    props.setEmail("self-admin@example.com");
    props.setPassword("AdminInit123!");
    new AdminBootstrapConfig(props, systemAdminRepository, companyAccountRepository, passwordEncoder)
        .bootstrapSystemAdmin()
        .run(new DefaultApplicationArguments());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("self-admin@example.com", "AdminInit123!"))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("new-admin@example.com", "AdminNewPass789!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountType").value("SYSTEM_ADMIN"));
  }
}
