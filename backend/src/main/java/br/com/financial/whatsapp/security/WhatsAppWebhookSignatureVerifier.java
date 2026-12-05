package br.com.financial.whatsapp.security;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class WhatsAppWebhookSignatureVerifier {

  private static final String PREFIX = "sha256=";

  private final WhatsAppProperties properties;

  public WhatsAppWebhookSignatureVerifier(WhatsAppProperties properties) {
    this.properties = properties;
  }

  public boolean isValid(byte[] rawBody, String signatureHeader) {
    String secret = properties.getAppSecret();
    if (secret == null
        || secret.isBlank()
        || rawBody == null
        || signatureHeader == null
        || !signatureHeader.startsWith(PREFIX)) {
      return false;
    }
    try {
      byte[] expectedBytes = HexFormat.of().parseHex(signatureHeader.substring(PREFIX.length()));
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] actualBytes = mac.doFinal(rawBody);
      return MessageDigest.isEqual(actualBytes, expectedBytes);
    } catch (Exception ex) {
      return false;
    }
  }
}
