package br.com.financial.desktop;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.LogoutRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.security.DesktopApiTokenFilter;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@TestPropertySource(
    properties = {
      "app.desktop.api-token=test-desktop-secret-token",
      "app.desktop.exit-jvm-on-shutdown=false"
    })
class DesktopSecurityAndLifecycleIntegrationTest extends AbstractSqliteIntegrationTest {

  private static final String DESKTOP_TOKEN = "test-desktop-secret-token";

  @Test
  void shouldAllowHealthProbeWithoutTokenAndEnforceDesktopTokenOnApiEndpoints()
      throws Exception {
    mockMvc
        .perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));

    mockMvc.perform(get("/api/desktop/status")).andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            get("/api/desktop/status").header(DesktopApiTokenFilter.HEADER_NAME, "wrong-token"))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            get("/api/desktop/status").header(DesktopApiTokenFilter.HEADER_NAME, DESKTOP_TOKEN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.edition").value("DESKTOP"))
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.database").value("SQLITE"));

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("admin@desktop.local", "AdminPass123!"))))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void shouldRevokeAccessAndRefreshTokensOnLogout() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .header(DesktopApiTokenFilter.HEADER_NAME, DESKTOP_TOKEN)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Tray Store Ltda",
                                "contact@traystore.test",
                                null,
                                null,
                                "owner@traystore.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();

    var tokens =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(),
            br.com.financial.auth.dto.AuthTokenResponse.class);

    mockMvc
        .perform(
            get("/api/auth/me")
                .header(DesktopApiTokenFilter.HEADER_NAME, DESKTOP_TOKEN)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/auth/logout")
                .header(DesktopApiTokenFilter.HEADER_NAME, DESKTOP_TOKEN)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new LogoutRequest(tokens.refreshToken()))))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/auth/me")
                .header(DesktopApiTokenFilter.HEADER_NAME, DESKTOP_TOKEN)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/auth/refresh")
                .header(DesktopApiTokenFilter.HEADER_NAME, DESKTOP_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RefreshTokenRequest(tokens.refreshToken()))))
        .andExpect(status().isUnauthorized());
  }
}
