package br.com.financial.desktop;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.security.DesktopApiTokenFilter;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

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
}
