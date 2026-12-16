package br.com.financial.whatsapp.security;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class WhatsAppSignatureValidator {

  private static final String HMAC_SHA256 = "HmacSHA256";
  private static final String SIGNATURE_PREFIX = "sha256=";

  private final WhatsAppProperties whatsAppProperties;

  public boolean isVerifyTokenValid(String providedToken) {
    String expected = whatsAppProperties.getWebhookVerifyToken();
    if (!StringUtils.hasText(expected) || !StringUtils.hasText(providedToken)) {
      return false;
    }
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8),
        providedToken.getBytes(StandardCharsets.UTF_8));
  }

  public boolean isSignatureValid(String rawPayload, String signatureHeader) {
    String secret = whatsAppProperties.getAppSecret();
    if (!StringUtils.hasText(secret)
        || rawPayload == null
        || !StringUtils.hasText(signatureHeader)
        || !signatureHeader.startsWith(SIGNATURE_PREFIX)) {
      return false;
    }
    String expectedSignature = computeSignatureHeader(rawPayload, secret);
    return MessageDigest.isEqual(
        expectedSignature.getBytes(StandardCharsets.UTF_8),
        signatureHeader.getBytes(StandardCharsets.UTF_8));
  }

  public static String computeSignatureHeader(String rawPayload, String appSecret) {
    try {
      Mac mac = Mac.getInstance(HMAC_SHA256);
      SecretKeySpec keySpec =
          new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
      mac.init(keySpec);
      byte[] digest = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
      return SIGNATURE_PREFIX + HexFormat.of().formatHex(digest);
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException("Failed to compute HMAC-SHA256 webhook signature", ex);
    }
  }
}
