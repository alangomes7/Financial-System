package br.com.financial.whatsapp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.auth.AccountType;
import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.whatsapp.dto.EmbeddedSignupRequest;
import br.com.financial.whatsapp.dto.WhatsAppIntegrationResponse;
import br.com.financial.whatsapp.dto.WhatsAppMessageResponse;
import br.com.financial.whatsapp.dto.WhatsAppMessageStatusResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupStatusResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupStatusResponse.MessagingCapabilities;
import br.com.financial.whatsapp.dto.WhatsAppTextMessageRequest;
import br.com.financial.whatsapp.entity.WhatsAppMessagePurpose;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageType;
import br.com.financial.whatsapp.service.WhatsAppIntegrationService;
import br.com.financial.whatsapp.service.WhatsAppMediaService;
import br.com.financial.whatsapp.service.WhatsAppMessageService;
import br.com.financial.whatsapp.service.WhatsAppPolicyService;
import br.com.financial.whatsapp.service.WhatsAppTemplateService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

class WhatsAppControllerTest {

  private PrincipalResolver principalResolver;
  private WhatsAppIntegrationService integrationService;
  private WhatsAppMessageService messageService;
  private WhatsAppController controller;

  private final UUID companyId = UUID.randomUUID();
  private final UUID accountId = UUID.randomUUID();
  private final Authentication auth = mock(Authentication.class);

  @BeforeEach
  void setUp() {
    principalResolver = mock(PrincipalResolver.class);
    integrationService = mock(WhatsAppIntegrationService.class);
    messageService = mock(WhatsAppMessageService.class);
    controller =
        new WhatsAppController(
            principalResolver,
            integrationService,
            messageService,
            mock(WhatsAppMediaService.class),
            mock(WhatsAppTemplateService.class),
            mock(WhatsAppPolicyService.class));
    when(principalResolver.requireCompany(auth))
        .thenReturn(new AuthenticatedPrincipal(accountId, AccountType.COMPANY, companyId));
  }

  @Test
  void derivesCompanyIdStrictlyFromJwtPrincipal() {
    WhatsAppIntegrationResponse integration =
        new WhatsAppIntegrationResponse(
            "CONNECTED",
            true,
            "waba-1",
            "Alpha WABA",
            "APPROVED",
            "pn-1",
            "+5511999990000",
            "Alpha",
            true,
            Instant.now(),
            Instant.now(),
            Instant.now(),
            null,
            null,
            true,
            true,
            true,
            "app-1",
            "cfg-1",
            "v24.0");
    when(integrationService.getIntegration(companyId)).thenReturn(integration);

    var response = controller.getIntegration(auth);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(integration);

    WhatsAppSetupStatusResponse setupStatus =
        new WhatsAppSetupStatusResponse(
            true,
            true,
            true,
            "CONNECTED",
            "app-1",
            "cfg-1",
            "v24.0",
            "+5511999990000",
            "Alpha",
            "waba-1",
            "Alpha WABA",
            "APPROVED",
            true,
            Instant.now(),
            Instant.now(),
            new MessagingCapabilities(true, true, true, true, 2));
    when(integrationService.getSetupStatus(companyId)).thenReturn(setupStatus);
    assertThat(controller.getSetupStatus(auth).getBody()).isEqualTo(setupStatus);

    when(integrationService.verifyConnection(companyId, accountId)).thenReturn(integration);
    assertThat(controller.verifyConnection(auth).getBody()).isEqualTo(integration);

    EmbeddedSignupRequest signup =
        new EmbeddedSignupRequest("code-1", "waba-1", "pn-1", null, null);
    when(integrationService.connectEmbeddedSignup(companyId, accountId, signup))
        .thenReturn(integration);
    assertThat(controller.connectEmbeddedSignup(signup, auth).getBody()).isEqualTo(integration);
    verify(integrationService).connectEmbeddedSignup(companyId, accountId, signup);
  }

  @Test
  void queuesTextMessageAndFetchesStatusScopedToAuthenticatedCompany() {
    UUID customerId = UUID.randomUUID();
    UUID msgId = UUID.randomUUID();
    WhatsAppTextMessageRequest req =
        new WhatsAppTextMessageRequest(
            customerId,
            null,
            WhatsAppMessagePurpose.PAYMENT_CONFIRMATION,
            "Pagamento confirmado",
            null,
            null,
            null,
            "idem-1");
    WhatsAppMessageResponse msg =
        new WhatsAppMessageResponse(
            msgId,
            customerId,
            "Maria",
            null,
            "5511999991111",
            WhatsAppMessageType.TEXT,
            WhatsAppMessagePurpose.PAYMENT_CONFIRMATION,
            "Pagamento confirmado",
            null,
            null,
            null,
            WhatsAppMessageStatus.QUEUED,
            null,
            "idem-1",
            null,
            0,
            Instant.now(),
            false,
            null,
            Instant.now(),
            null,
            null,
            null,
            null);
    when(messageService.queueTextOrTemplateMessage(eq(companyId), eq(accountId), any()))
        .thenReturn(msg);

    var sent = controller.sendText(req, auth);
    assertThat(sent.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(sent.getBody().id()).isEqualTo(msgId);

    WhatsAppMessageStatusResponse statusResponse =
        new WhatsAppMessageStatusResponse(
            msgId,
            WhatsAppMessageStatus.DELIVERED,
            "wamid.1",
            null,
            0,
            null,
            false,
            Instant.now(),
            Instant.now(),
            null,
            null,
            List.of());
    when(messageService.getMessageStatus(companyId, msgId)).thenReturn(statusResponse);
    assertThat(controller.getMessageStatus(msgId, auth).getBody().status())
        .isEqualTo(WhatsAppMessageStatus.DELIVERED);
  }
}
