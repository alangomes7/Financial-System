package br.com.financial.whatsapp.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.whatsapp")
public class WhatsAppProperties {

  private String apiBaseUrl = "https://graph.facebook.com";
  private String apiVersion = "v21.0";
  private String webhookVerifyToken = "local-dev-verify-token";
  private String appSecret = "local-dev-app-secret";
  private String encryptionKey = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
  private String embeddedSignupAppId = "";
  private String embeddedSignupConfigId = "";
  private int tokenExpiryWarningDays = 7;
}
