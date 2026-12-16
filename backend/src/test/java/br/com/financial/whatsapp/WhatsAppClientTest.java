package br.com.financial.whatsapp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.whatsapp.client.WhatsAppClient;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class WhatsAppClientTest {

  private HttpServer server;
  private WhatsAppClient client;
  private final AtomicInteger statusCodeToReturn = new AtomicInteger(200);
  private final AtomicReference<String> bodyToReturn =
      new AtomicReference<>("{\"messages\":[{\"id\":\"wamid.test123\"}]}");
  private final AtomicReference<String> lastRequestBody = new AtomicReference<>();
  private final AtomicReference<String> lastAuthHeader = new AtomicReference<>();

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext(
        "/v21.0/phone-123/messages",
        exchange -> {
          lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
          lastRequestBody.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          byte[] bytes = bodyToReturn.get().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(statusCodeToReturn.get(), bytes.length);
          try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
          }
        });
    server.start();

    WhatsAppProperties properties = new WhatsAppProperties();
    properties.setApiBaseUrl("http://localhost:" + server.getAddress().getPort());
    properties.setApiVersion("v21.0");
    client = new WhatsAppClient(properties, new ObjectMapper());
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void shouldSendTextDocumentImageAndTemplateMessagesAndClassifyErrors() {
    NotificationResult text =
        client.sendTextMessage("phone-123", "secret-tok", "+55 (11) 99999-8888", "Hello!");
    assertThat(text.success()).isTrue();
    assertThat(text.status()).isEqualTo(NotificationStatus.SENT);
    assertThat(text.externalMessageId()).isEqualTo("wamid.test123");
    assertThat(lastAuthHeader.get()).isEqualTo("Bearer secret-tok");
    assertThat(lastRequestBody.get()).contains("\"to\":\"5511999998888\"");
    assertThat(lastRequestBody.get()).contains("\"type\":\"text\"");

    NotificationResult doc =
        client.sendDocumentMessage(
            "phone-123",
            "secret-tok",
            "5511999998888",
            "https://cdn.example.com/inv.pdf",
            "inv.pdf",
            "Invoice");
    assertThat(doc.success()).isTrue();
    assertThat(lastRequestBody.get()).contains("\"type\":\"document\"");

    NotificationResult img =
        client.sendImageMessage(
            "phone-123", "secret-tok", "5511999998888", "https://cdn.example.com/qr.png", "QR");
    assertThat(img.success()).isTrue();
    assertThat(lastRequestBody.get()).contains("\"type\":\"image\"");

    NotificationResult tpl =
        client.sendTemplateMessage(
            "phone-123", "secret-tok", "5511999998888", "payment_due", "pt_BR", List.of("Alice"));
    assertThat(tpl.success()).isTrue();
    assertThat(lastRequestBody.get()).contains("\"type\":\"template\"");

    // Invalid phone number -> permanent failure without hitting server
    NotificationResult badPhone = client.sendTextMessage("phone-123", "secret-tok", "123", "Hi");
    assertThat(badPhone.success()).isFalse();
    assertThat(badPhone.retryable()).isFalse();

    // 429 rate limit -> temporary retryable failure
    statusCodeToReturn.set(429);
    bodyToReturn.set("{\"error\":{\"message\":\"Rate limit\"}}");
    NotificationResult rateLimit =
        client.sendTextMessage("phone-123", "secret-tok", "5511999998888", "Hi");
    assertThat(rateLimit.success()).isFalse();
    assertThat(rateLimit.retryable()).isTrue();

    // 400 bad request -> permanent failure
    statusCodeToReturn.set(400);
    NotificationResult badRequest =
        client.sendTextMessage("phone-123", "secret-tok", "5511999998888", "Hi");
    assertThat(badRequest.success()).isFalse();
    assertThat(badRequest.retryable()).isFalse();
  }
}
