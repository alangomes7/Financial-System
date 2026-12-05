package br.com.financial.whatsapp.config;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Validates platform-level Meta WhatsApp Cloud API infrastructure configuration on startup without
 * logging secret values or blocking application boot.
 */
@Component
public class WhatsAppPlatformConfigValidator {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppPlatformConfigValidator.class);

  private final WhatsAppProperties properties;

  public WhatsAppPlatformConfigValidator(WhatsAppProperties properties) {
    this.properties = properties;
  }

  @PostConstruct
  public void validateOnStartup() {
    if (properties.isEmbeddedSignupEnabled() && properties.isWebhookConfigured()) {
      log.info(
          "WhatsApp platform infrastructure configured (Graph API {}, Embedded Signup enabled, webhook verification enabled).",
          properties.getGraphApiVersion());
      return;
    }

    List<String> missing = new ArrayList<>();
    if (!properties.isAppIdConfigured()) {
      missing.add("APP_WHATSAPP_META_APP_ID");
    }
    if (!properties.isAppSecretConfigured()) {
      missing.add("APP_WHATSAPP_META_APP_SECRET");
    }
    if (!properties.isEmbeddedSignupConfigIdConfigured()) {
      missing.add("APP_WHATSAPP_EMBEDDED_SIGNUP_CONFIG_ID");
    }
    if (!properties.isWebhookVerifyTokenConfigured()) {
      missing.add("APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN");
    }
    String keyStatus = properties.getTokenEncryptionKeyStatus();
    if (!"CONFIGURED".equals(keyStatus)) {
      missing.add("APP_WHATSAPP_TOKEN_ENCRYPTION_KEY (" + keyStatus + ")");
    }

    log.warn(
        "WhatsApp platform configuration incomplete; missing or invalid infrastructure keys: {}",
        String.join(", ", missing));
  }
}
