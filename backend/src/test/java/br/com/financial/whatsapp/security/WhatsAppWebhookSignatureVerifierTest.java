package br.com.financial.whatsapp.security;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class WhatsAppWebhookSignatureVerifierTest {

  @Test
  void acceptsValidHmacSha256AndRejectsTamperedOrMissingSignature() throws Exception {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setAppSecret("meta-app-secret-123");
    WhatsAppWebhookSignatureVerifier verifier = new WhatsAppWebhookSignatureVerifier(props);

    byte[] raw = "{\"entry\":[]}".getBytes(StandardCharsets.UTF_8);
    String validSig = "sha256=" + hmac("meta-app-secret-123", raw);

    assertThat(verifier.isValid(raw, validSig)).isTrue();
    assertThat(verifier.isValid(raw, "sha256=deadbeef")).isFalse();
    assertThat(verifier.isValid(raw, null)).isFalse();
    assertThat(verifier.isValid("{\"entry\":[1]}".getBytes(StandardCharsets.UTF_8), validSig))
        .isFalse();

    props.setAppSecret("");
    assertThat(verifier.isValid(raw, validSig)).isFalse();
  }

  private static String hmac(String secret, byte[] data) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return HexFormat.of().formatHex(mac.doFinal(data));
  }
}
