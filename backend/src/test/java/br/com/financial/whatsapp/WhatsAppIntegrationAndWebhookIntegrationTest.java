package br.com.financial.whatsapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.notification.dto.NotificationAttachmentDto;
import br.com.financial.notification.dto.NotificationRequest;
import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderDelivery;
import br.com.financial.support.AbstractIntegrationTest;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.dto.ConnectWhatsAppRequest;
import br.com.financial.whatsapp.dto.RotateWhatsAppTokenRequest;
import br.com.financial.whatsapp.entity.WhatsAppIntegration;
import br.com.financial.whatsapp.provider.WhatsAppCloudProvider;
import br.com.financial.whatsapp.security.WhatsAppSignatureValidator;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class WhatsAppIntegrationAndWebhookIntegrationTest extends AbstractIntegrationTest {

  @Autowired private WhatsAppCloudProvider whatsAppCloudProvider;
  @Autowired private WhatsAppProperties whatsAppProperties;
  @Autowired private Clock clock;

  private HttpServer stubServer;

  @AfterEach
  void stopStubServer() {
    if (stubServer != null) {
      stubServer.stop(0);
      stubServer = null;
    }
  }

  @Test
  void shouldSupportOnboardingTokenEncryptionCloudProviderStubAndIdempotentWebhooksWithIsolation()
      throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    UUID companyAId =
        createCompany(
            adminTokens.accessToken(),
            "11222333000181",
            "Company Alpha",
            "alpha@company.com",
            "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Company Beta",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System Admin cannot access company WhatsApp endpoints
    mockMvc
        .perform(
            get("/api/whatsapp/integration")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    // Setup instructions before connecting
    mockMvc
        .perform(
            get("/api/whatsapp/setup-instructions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.connected").value(false))
        .andExpect(jsonPath("$.webhookCallbackPath").value("/api/webhooks/whatsapp"));

    // Connect via Embedded Signup endpoint; token encrypted at rest and never returned in JSON
    String rawToken = "EAAG-alpha-secret-token";
    mockMvc
        .perform(
            post("/api/whatsapp/integration/embedded-signup")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ConnectWhatsAppRequest(
                            "waba-alpha-1",
                            "phone-alpha-1",
                            "+55 11 99999-0001",
                            rawToken,
                            Instant.now(clock).plusSeconds(86400 * 30)))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONNECTED"))
        .andExpect(jsonPath("$.tokenConfigured").value(true))
        .andExpect(jsonPath("$.tokenStatus").value("VALID"))
        .andExpect(jsonPath("$.encryptedAccessToken").doesNotExist())
        .andExpect(jsonPath("$.accessToken").doesNotExist());

    WhatsAppIntegration persistedIntegration =
        whatsAppIntegrationRepository.findByCompanyId(companyAId).orElseThrow();
    assertThat(persistedIntegration.getEncryptedAccessToken()).isNotBlank();
    assertThat(persistedIntegration.getEncryptedAccessToken()).doesNotContain(rawToken);

    // Company Beta cannot claim Company Alpha's phoneNumberId -> 409 Conflict
    mockMvc
        .perform(
            put("/api/whatsapp/integration")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new ConnectWhatsAppRequest(
                            "waba-beta-1", "phone-alpha-1", null, "EAAG-beta-token", null))))
        .andExpect(status().isConflict());

    // Company Beta cannot see Company Alpha's integration
    mockMvc
        .perform(
            get("/api/whatsapp/integration")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Rotate token
    String rotatedToken = "EAAG-alpha-rotated-token";
    mockMvc
        .perform(
            post("/api/whatsapp/integration/rotate-token")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new RotateWhatsAppTokenRequest(
                            rotatedToken, Instant.now(clock).plusSeconds(3600)))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tokenStatus").value("EXPIRING_SOON"));

    // Start local stub Graph API server and test WhatsAppCloudProvider.send(...)
    stubServer = HttpServer.create(new InetSocketAddress(0), 0);
    stubServer.createContext(
        "/v21.0/phone-alpha-1/messages",
        exchange -> {
          String auth = exchange.getRequestHeaders().getFirst("Authorization");
          String response =
              ("Bearer " + rotatedToken).equals(auth)
                  ? "{\"messages\":[{\"id\":\"wamid.cloud.999\"}]}"
                  : "{\"error\":{\"message\":\"Unauthorized\"}}";
          int code = ("Bearer " + rotatedToken).equals(auth) ? 200 : 401;
          byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(code, bytes.length);
          try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
          }
        });
    stubServer.start();
    whatsAppProperties.setApiBaseUrl("http://localhost:" + stubServer.getAddress().getPort());

    CustomerResponse alice =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Alice", "+5511999991111");

    // Seed a reminder with externalMessageId matching wamid.cloud.999 via send + cloud provider verification
    MvcResult reminderRes =
        mockMvc
            .perform(
                post("/api/reminders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReminderRequest(
                                alice.id(),
                                null,
                                NotificationChannel.WHATSAPP,
                                "Invoice reminder",
                                null,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    ReminderResponse reminderDto =
        objectMapper.readValue(reminderRes.getResponse().getContentAsString(), ReminderResponse.class);

    NotificationResult cloudResult =
        whatsAppCloudProvider.send(
            new NotificationRequest(
                companyAId,
                reminderDto.id(),
                NotificationChannel.WHATSAPP,
                "Alice",
                "+5511999991111",
                "Invoice reminder",
                List.of(
                    new NotificationAttachmentDto(
                        "invoice.pdf",
                        "https://cdn.example.com/invoice.pdf",
                        "application/pdf",
                        1024L))));
    assertThat(cloudResult.success()).isTrue();
    assertThat(cloudResult.externalMessageId()).isEqualTo("wamid.cloud.999");

    // Mark reminder and delivery as SENT with wamid.cloud.999 so webhook updates can be verified end-to-end
    Reminder reminderEntity = reminderRepository.findById(reminderDto.id()).orElseThrow();
    reminderEntity.setStatus(NotificationStatus.SENT);
    reminderEntity.setSentAt(Instant.now(clock));
    reminderEntity.setExternalMessageId("wamid.cloud.999");
    reminderRepository.save(reminderEntity);

    ReminderDelivery deliveryEntity = new ReminderDelivery();
    deliveryEntity.setCompanyId(companyAId);
    deliveryEntity.setReminderId(reminderEntity.getId());
    deliveryEntity.setAttemptNumber(1);
    deliveryEntity.setProviderName("WHATSAPP_CLOUD");
    deliveryEntity.setStatus(NotificationStatus.SENT);
    deliveryEntity.setExternalMessageId("wamid.cloud.999");
    reminderDeliveryRepository.save(deliveryEntity);

    // Webhook verification: valid vs invalid token
    mockMvc
        .perform(
            get("/api/webhooks/whatsapp")
                .param("hub.mode", "subscribe")
                .param("hub.verify_token", "test-verify-token")
                .param("hub.challenge", "challenge-123"))
        .andExpect(status().isOk())
        .andExpect(content().string("challenge-123"));

    mockMvc
        .perform(
            get("/api/webhooks/whatsapp")
                .param("hub.mode", "subscribe")
                .param("hub.verify_token", "wrong-token")
                .param("hub.challenge", "challenge-123"))
        .andExpect(status().isForbidden());

    // Webhook event: invalid HMAC signature -> 401
    String deliveredPayload =
        """
        {
          "object": "whatsapp_business_account",
          "entry": [{
            "id": "waba-alpha-1",
            "changes": [{
              "value": {
                "metadata": {"phone_number_id": "phone-alpha-1"},
                "statuses": [{
                  "id": "wamid.cloud.999",
                  "status": "delivered",
                  "timestamp": "1765840000"
                }]
              },
              "field": "messages"
            }]
          }]
        }
        """;

    mockMvc
        .perform(
            post("/api/webhooks/whatsapp")
                .header("X-Hub-Signature-256", "sha256=invalid")
                .contentType(MediaType.APPLICATION_JSON)
                .content(deliveredPayload))
        .andExpect(status().isUnauthorized());

    // Valid delivered webhook transitions SENT -> DELIVERED
    String deliveredSig =
        WhatsAppSignatureValidator.computeSignatureHeader(deliveredPayload, "test-app-secret");
    mockMvc
        .perform(
            post("/api/webhooks/whatsapp")
                .header("X-Hub-Signature-256", deliveredSig)
                .contentType(MediaType.APPLICATION_JSON)
                .content(deliveredPayload))
        .andExpect(status().isOk());

    Reminder afterDelivered = reminderRepository.findById(reminderEntity.getId()).orElseThrow();
    assertThat(afterDelivered.getStatus()).isEqualTo(NotificationStatus.DELIVERED);
    assertThat(afterDelivered.getDeliveredAt()).isNotNull();
    assertThat(afterDelivered.getReadAt()).isNull();

    // Duplicate delivered webhook is idempotently ignored
    mockMvc
        .perform(
            post("/api/webhooks/whatsapp")
                .header("X-Hub-Signature-256", deliveredSig)
                .contentType(MediaType.APPLICATION_JSON)
                .content(deliveredPayload))
        .andExpect(status().isOk());
    assertThat(webhookEventRepository.findAllByCompanyIdOrderByReceivedAtDesc(companyAId))
        .hasSize(1);

    // Valid read webhook transitions DELIVERED -> READ
    String readPayload =
        """
        {
          "object": "whatsapp_business_account",
          "entry": [{
            "id": "waba-alpha-1",
            "changes": [{
              "value": {
                "metadata": {"phone_number_id": "phone-alpha-1"},
                "statuses": [{
                  "id": "wamid.cloud.999",
                  "status": "read",
                  "timestamp": "1765840060"
                }]
              },
              "field": "messages"
            }]
          }]
        }
        """;
    String readSig =
        WhatsAppSignatureValidator.computeSignatureHeader(readPayload, "test-app-secret");
    mockMvc
        .perform(
            post("/api/webhooks/whatsapp")
                .header("X-Hub-Signature-256", readSig)
                .contentType(MediaType.APPLICATION_JSON)
                .content(readPayload))
        .andExpect(status().isOk());

    Reminder afterRead = reminderRepository.findById(reminderEntity.getId()).orElseThrow();
    assertThat(afterRead.getStatus()).isEqualTo(NotificationStatus.READ);
    assertThat(afterRead.getDeliveredAt()).isNotNull();
    assertThat(afterRead.getReadAt()).isNotNull();

    // Disconnect integration clears token & updates status
    mockMvc
        .perform(
            post("/api/whatsapp/integration/disconnect")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DISCONNECTED"))
        .andExpect(jsonPath("$.tokenConfigured").value(false))
        .andExpect(jsonPath("$.tokenStatus").value("MISSING"));
  }

  private CustomerResponse createCustomer(
      String token, String cpf, String name, String whatsapp) throws Exception {
    MvcResult result =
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
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), CustomerResponse.class);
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
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private UUID createCompany(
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
    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }
}
