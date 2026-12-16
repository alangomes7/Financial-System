package br.com.financial.whatsapp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.security.CredentialEncryptionService;
import org.junit.jupiter.api.Test;

class CredentialEncryptionServiceTest {

  @Test
  void shouldEncryptWithRandomIvAndDecryptRoundTrip() {
    WhatsAppProperties properties = new WhatsAppProperties();
    properties.setEncryptionKey("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
    CredentialEncryptionService service = new CredentialEncryptionService(properties);

    String token = "EAAGm0PX4ZCpsBA-secret-token";
    String encrypted1 = service.encrypt(token);
    String encrypted2 = service.encrypt(token);

    assertThat(encrypted1).isNotEqualTo(token);
    assertThat(encrypted1).isNotEqualTo(encrypted2);
    assertThat(service.decrypt(encrypted1)).isEqualTo(token);
    assertThat(service.decrypt(encrypted2)).isEqualTo(token);
    assertThat(service.decrypt("")).isEmpty();
  }
}
