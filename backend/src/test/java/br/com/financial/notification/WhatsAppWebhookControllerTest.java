package br.com.financial.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class WhatsAppWebhookControllerTest {

  @Test
  void verifiesWebhookChallengeWhenTokenMatches() {
    WhatsAppProperties properties = new WhatsAppProperties();
    properties.setWebhookVerifyToken("my-verify-token");
    ReminderService reminderService = mock(ReminderService.class);
    WhatsAppWebhookController controller =
        new WhatsAppWebhookController(properties, reminderService);

    ResponseEntity<String> ok =
        controller.verifyWebhook("subscribe", "my-verify-token", "challenge-123");
    assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(ok.getBody()).isEqualTo("challenge-123");

    ResponseEntity<String> bad =
        controller.verifyWebhook("subscribe", "wrong-token", "challenge-123");
    assertThat(bad.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
  }

  @Test
  void acceptsSignedWebhookAndAppliesStatusUpdate() throws Exception {
    WhatsAppProperties properties = new WhatsAppProperties();
    properties.setAppSecret("super-secret-app-key");
    ReminderService reminderService = mock(ReminderService.class);
    WhatsAppWebhookController controller =
        new WhatsAppWebhookController(properties, reminderService);

    String json =
        """
        {
          "entry": [
            {
              "changes": [
                {
                  "value": {
                    "statuses": [
                      {
                        "id": "wamid.abc",
                        "status": "delivered"
                      }
                    ]
                  }
                }
              ]
            }
          ]
        }
        """;
    byte[] body = json.getBytes(StandardCharsets.UTF_8);
    String sig = "sha256=" + hmacSha256Hex("super-secret-app-key", body);

    ResponseEntity<Void> response = controller.receiveWebhook(sig, body);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(reminderService).applyWhatsAppWebhookStatus("wamid.abc", "delivered", null);

    ResponseEntity<Void> rejected = controller.receiveWebhook("sha256=deadbeef", body);
    assertThat(rejected.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
  }

  private static String hmacSha256Hex(String secret, byte[] data) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return HexFormat.of().formatHex(mac.doFinal(data));
  }
}
