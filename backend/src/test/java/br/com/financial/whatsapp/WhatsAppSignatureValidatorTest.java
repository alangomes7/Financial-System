package br.com.financial.whatsapp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.security.WhatsAppSignatureValidator;
import org.junit.jupiter.api.Test;

class WhatsAppSignatureValidatorTest {

  @Test
  void shouldValidateHmacSignatureAndVerifyToken() {
    WhatsAppProperties properties = new WhatsAppProperties();
    properties.setAppSecret("my-app-secret");
    properties.setWebhookVerifyToken("my-verify-token");
    WhatsAppSignatureValidator validator = new WhatsAppSignatureValidator(properties);

    String payload = "{\"entry\":[{\"id\":\"123\"}]}";
    String validSignature =
        WhatsAppSignatureValidator.computeSignatureHeader(payload, "my-app-secret");

    assertThat(validator.isSignatureValid(payload, validSignature)).isTrue();
    assertThat(validator.isSignatureValid(payload + " ", validSignature)).isFalse();
    assertThat(validator.isSignatureValid(payload, "sha256=deadbeef")).isFalse();
    assertThat(validator.isSignatureValid(payload, null)).isFalse();

    assertThat(validator.isVerifyTokenValid("my-verify-token")).isTrue();
    assertThat(validator.isVerifyTokenValid("wrong-token")).isFalse();
  }
}
