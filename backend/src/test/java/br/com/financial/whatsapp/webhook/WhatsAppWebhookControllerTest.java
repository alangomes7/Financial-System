package br.com.financial.whatsapp.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppWebhookEventEntity;
import br.com.financial.whatsapp.repository.WhatsAppWebhookEventRepository;
import br.com.financial.whatsapp.security.WhatsAppWebhookSignatureVerifier;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class WhatsAppWebhookControllerTest {

  @Test
  void verifiesHubChallengeAndRejectsInvalidVerifyToken() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setWebhookVerifyToken("verify-me");
    WhatsAppWebhookController controller =
        new WhatsAppWebhookController(
            props,
            new WhatsAppWebhookSignatureVerifier(props),
            mock(WhatsAppWebhookEventRepository.class),
            mock(WhatsAppWebhookProcessor.class));

    ResponseEntity<String> ok = controller.verify("subscribe", "verify-me", "chal-1");
    assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(ok.getBody()).isEqualTo("chal-1");

    ResponseEntity<String> forbidden = controller.verify("subscribe", "bad", "chal-1");
    assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
  }

  @Test
  void persistsEventBeforeAsyncDispatchAndDeduplicatesRepeats() throws Exception {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setAppSecret("app-secret-xyz");
    WhatsAppWebhookEventRepository eventRepo = mock(WhatsAppWebhookEventRepository.class);
    WhatsAppWebhookProcessor processor = mock(WhatsAppWebhookProcessor.class);
    WhatsAppWebhookController controller =
        new WhatsAppWebhookController(
            props, new WhatsAppWebhookSignatureVerifier(props), eventRepo, processor);

    byte[] raw = "{\"entry\":[]}".getBytes(StandardCharsets.UTF_8);
    String sig = "sha256=" + hmac("app-secret-xyz", raw);
    UUID eventId = UUID.randomUUID();

    when(eventRepo.existsByEventKey(any())).thenReturn(false).thenReturn(true);
    when(eventRepo.saveAndFlush(any()))
        .thenAnswer(
            inv -> {
              WhatsAppWebhookEventEntity e = inv.getArgument(0);
              e.setId(eventId);
              return e;
            });

    ResponseEntity<Void> first = controller.receive(sig, raw);
    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(eventRepo).saveAndFlush(any());
    verify(processor).processAsync(eventId);

    ResponseEntity<Void> duplicate = controller.receive(sig, raw);
    assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(eventRepo).saveAndFlush(any());

    ResponseEntity<Void> badSig = controller.receive("sha256=deadbeef", raw);
    assertThat(badSig.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    verify(processor, never()).processAsync(null);
  }

  private static String hmac(String secret, byte[] data) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return HexFormat.of().formatHex(mac.doFinal(data));
  }
}
