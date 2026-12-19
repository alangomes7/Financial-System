package br.com.financial.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class TenantIsolationIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldStrictlyIsolateTenantsAndActorRoles() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);

    AuthTokenResponse adminTokens = login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    CompanyResponse companyA =
        createCompany(
            adminTokens.accessToken(),
            "11222333000181",
            "Company Alpha",
            "alpha@company.com",
            "alpha@login.com");
    CompanyResponse companyB =
        createCompany(
            adminTokens.accessToken(),
            "52998224725",
            "Company Beta",
            "beta@company.com",
            "beta@login.com");

    AuthTokenResponse companyATokens = login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse companyBTokens = login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // Company A cannot access platform admin endpoints
    mockMvc
        .perform(
            get("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isForbidden());

    // System Admin cannot access tenant-scoped company endpoints
    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    // Cross-actor refresh tokens must be rejected
    mockMvc
        .perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(adminTokens.refreshToken()))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/admin/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(companyATokens.refreshToken()))))
        .andExpect(status().isUnauthorized());

    // Spoofed companyId header or query parameter cannot switch tenant context
    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .header("X-Company-Id", companyB.id().toString())
                .param("companyId", companyB.id().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyA.id().toString()))
        .andExpect(jsonPath("$.name").value("Company Alpha"));

    // Alternating requests must never leak TenantContext across requests
    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyB.id().toString()))
        .andExpect(jsonPath("$.name").value("Company Beta"));

    mockMvc.perform(get("/api/company/me")).andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyA.id().toString()));

    // Company A cannot modify Company B via admin endpoints
    mockMvc
        .perform(
            put("/api/admin/companies/{id}", companyB.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            "52998224725",
                            "Tampered Beta",
                            "tampered@company.com",
                            null,
                            null))))
        .andExpect(status().isForbidden());

    // System Admin cannot call PUT /api/company/me
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            "11222333000181",
                            "Admin As Company",
                            "admin@company.com",
                            null,
                            null))))
        .andExpect(status().isForbidden());

    // Spoofed X-Company-Id / companyId on PUT /api/company/me only updates Company A
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .header("X-Company-Id", companyB.id().toString())
                .param("companyId", companyB.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            "11222333000181",
                            "Company Alpha Updated",
                            "alpha@company.com",
                            "+5511999991111",
                            null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyA.id().toString()))
        .andExpect(jsonPath("$.name").value("Company Alpha Updated"));

    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyB.id().toString()))
        .andExpect(jsonPath("$.name").value("Company Beta"));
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
    return objectMapper.readValue(result.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private CompanyResponse createCompany(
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
    return objectMapper.readValue(result.getResponse().getContentAsString(), CompanyResponse.class);
  }
}
