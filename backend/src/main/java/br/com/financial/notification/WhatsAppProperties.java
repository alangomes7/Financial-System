package br.com.financial.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.notifications.whatsapp")
public class WhatsAppProperties {

  private String apiUrl = "https://graph.facebook.com/v21.0";
  private String accessToken = "";
  private String phoneNumberId = "";
  private String webhookVerifyToken = "";
  private String appSecret = "";
  private String defaultCountryCode = "55";

  public String getApiUrl() {
    return apiUrl;
  }

  public void setApiUrl(String apiUrl) {
    this.apiUrl = apiUrl;
  }

  public String getAccessToken() {
    return accessToken;
  }

  public void setAccessToken(String accessToken) {
    this.accessToken = accessToken;
  }

  public String getPhoneNumberId() {
    return phoneNumberId;
  }

  public void setPhoneNumberId(String phoneNumberId) {
    this.phoneNumberId = phoneNumberId;
  }

  public String getWebhookVerifyToken() {
    return webhookVerifyToken;
  }

  public void setWebhookVerifyToken(String webhookVerifyToken) {
    this.webhookVerifyToken = webhookVerifyToken;
  }

  public String getAppSecret() {
    return appSecret;
  }

  public void setAppSecret(String appSecret) {
    this.appSecret = appSecret;
  }

  public String getDefaultCountryCode() {
    return defaultCountryCode;
  }

  public void setDefaultCountryCode(String defaultCountryCode) {
    this.defaultCountryCode = defaultCountryCode;
  }

  public boolean isConfigured() {
    return isNotBlank(apiUrl) && isNotBlank(accessToken) && isNotBlank(phoneNumberId);
  }

  public boolean isWebhookVerificationConfigured() {
    return isNotBlank(webhookVerifyToken);
  }

  public boolean isWebhookSignatureConfigured() {
    return isNotBlank(appSecret);
  }

  private static boolean isNotBlank(String value) {
    return value != null && !value.isBlank();
  }
}
