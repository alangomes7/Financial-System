package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.company.dto.CompanyAddressDto;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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
}
