package br.com.financial.whatsapp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.auth.AccountType;
import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.whatsapp.dto.AdminWhatsAppPlatformStatusResponse;
import br.com.financial.whatsapp.service.WhatsAppIntegrationService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

class AdminWhatsAppControllerTest {

  @Test
  void requiresSystemAdminAndReturnsMaskedPlatformStatus() {
    PrincipalResolver principalResolver = mock(PrincipalResolver.class);
    WhatsAppIntegrationService integrationService = mock(WhatsAppIntegrationService.class);
    AdminWhatsAppController controller =
        new AdminWhatsAppController(principalResolver, integrationService);
    Authentication auth = mock(Authentication.class);

    when(principalResolver.requireSystemAdmin(auth))
        .thenReturn(
            new AuthenticatedPrincipal(UUID.randomUUID(), AccountType.SYSTEM_ADMINISTRATOR, null));
    AdminWhatsAppPlatformStatusResponse status =
        new AdminWhatsAppPlatformStatusResponse(
            false,
            false,
            true,
            false,
            false,
            false,
            false,
            false,
            false,
            "MISSING",
            "v24.0",
            "/api/v1/whatsapp/webhook",
            0L,
            List.of());
    when(integrationService.getPlatformProviderStatus()).thenReturn(status);

    var response = controller.getPlatformStatus(auth);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(status);
    verify(principalResolver).requireSystemAdmin(auth);
    verify(integrationService).getPlatformProviderStatus();
  }
}
