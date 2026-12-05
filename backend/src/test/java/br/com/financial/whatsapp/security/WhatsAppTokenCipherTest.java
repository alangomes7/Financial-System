package br.com.financial.whatsapp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class WhatsAppTokenCipherTest {

  private static String randomKeyBase64() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }

  @Test
  void encryptsWithRandomIvAndDecryptsRoundTrip() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setTokenEncryptionKey(randomKeyBase64());
    WhatsAppTokenCipher cipher = new WhatsAppTokenCipher(props);

    String first = cipher.encrypt("EAAGm0PX4ZCpsBA...");
    String second = cipher.encrypt("EAAGm0PX4ZCpsBA...");

    assertThat(first).isNotEqualTo(second);
    assertThat(first).doesNotContain("EAAGm0PX4ZCpsBA");
    assertThat(cipher.decrypt(first)).isEqualTo("EAAGm0PX4ZCpsBA...");
    assertThat(cipher.decrypt(second)).isEqualTo("EAAGm0PX4ZCpsBA...");
  }

  @Test
  void rejectsInvalidOrMissingEncryptionKeys() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setTokenEncryptionKey("too-short");
    WhatsAppTokenCipher cipher = new WhatsAppTokenCipher(props);

    assertThatThrownBy(() -> cipher.encrypt("secret")).isInstanceOf(IllegalStateException.class);
  }
}
