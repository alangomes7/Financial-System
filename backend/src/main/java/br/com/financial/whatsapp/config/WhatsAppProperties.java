package br.com.financial.whatsapp.config;

import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component("tenantWhatsAppProperties")
@ConfigurationProperties(prefix = "app.whatsapp")
public class WhatsAppProperties {

  private String apiUrl = "https://graph.facebook.com/v24.0";
  private String appId;
  private String appSecret;
  private String embeddedSignupConfigId;
  private String redirectUri;
  private String tokenEncryptionKey;
  private String webhookVerifyToken;
  private String defaultCountryCode = "55";
  private boolean outboxEnabled = true;
  private long outboxPollIntervalMs = 5000L;
  private int outboxBatchSize = 20;
  private long webhookRetryIntervalMs = 30000L;
  private int maxRetries = 4;
  private long retryBaseDelaySeconds = 30L;
  private long maxImageSizeBytes = 5_242_880L;
  private long maxDocumentSizeBytes = 16_777_216L;
  private int rateLimitRequestsPerMinute = 60;
  private int connectTimeoutMs = 5000;
  private int readTimeoutMs = 15000;

  public String getApiUrl() {
    return apiUrl;
  }

  public void setApiUrl(String apiUrl) {
    this.apiUrl = apiUrl;
  }

  public String getAppId() {
    return appId;
  }

  public void setAppId(String appId) {
    this.appId = appId;
  }

  public String getAppSecret() {
    return appSecret;
  }

  public void setAppSecret(String appSecret) {
    this.appSecret = appSecret;
  }

  public String getEmbeddedSignupConfigId() {
    return embeddedSignupConfigId;
  }

  public void setEmbeddedSignupConfigId(String embeddedSignupConfigId) {
    this.embeddedSignupConfigId = embeddedSignupConfigId;
  }

  public String getRedirectUri() {
    return redirectUri;
  }

  public void setRedirectUri(String redirectUri) {
    this.redirectUri = redirectUri;
  }

  public String getTokenEncryptionKey() {
    return tokenEncryptionKey;
  }

  public void setTokenEncryptionKey(String tokenEncryptionKey) {
    this.tokenEncryptionKey = tokenEncryptionKey;
  }

  public String getWebhookVerifyToken() {
    return webhookVerifyToken;
  }

  public void setWebhookVerifyToken(String webhookVerifyToken) {
    this.webhookVerifyToken = webhookVerifyToken;
  }

  public String getDefaultCountryCode() {
    return defaultCountryCode;
  }

  public void setDefaultCountryCode(String defaultCountryCode) {
    this.defaultCountryCode = defaultCountryCode;
  }

  public boolean isOutboxEnabled() {
    return outboxEnabled;
  }

  public void setOutboxEnabled(boolean outboxEnabled) {
    this.outboxEnabled = outboxEnabled;
  }

  public long getOutboxPollIntervalMs() {
    return outboxPollIntervalMs;
  }

  public void setOutboxPollIntervalMs(long outboxPollIntervalMs) {
    this.outboxPollIntervalMs = outboxPollIntervalMs;
  }

  public int getOutboxBatchSize() {
    return outboxBatchSize;
  }

  public void setOutboxBatchSize(int outboxBatchSize) {
    this.outboxBatchSize = outboxBatchSize;
  }

  public long getWebhookRetryIntervalMs() {
    return webhookRetryIntervalMs;
  }

  public void setWebhookRetryIntervalMs(long webhookRetryIntervalMs) {
    this.webhookRetryIntervalMs = webhookRetryIntervalMs;
  }

  public int getMaxRetries() {
    return maxRetries;
  }

  public void setMaxRetries(int maxRetries) {
    this.maxRetries = maxRetries;
  }

  public long getRetryBaseDelaySeconds() {
    return retryBaseDelaySeconds;
  }

  public void setRetryBaseDelaySeconds(long retryBaseDelaySeconds) {
    this.retryBaseDelaySeconds = retryBaseDelaySeconds;
  }

  public long getMaxImageSizeBytes() {
    return maxImageSizeBytes;
  }

  public void setMaxImageSizeBytes(long maxImageSizeBytes) {
    this.maxImageSizeBytes = maxImageSizeBytes;
  }

  public long getMaxDocumentSizeBytes() {
    return maxDocumentSizeBytes;
  }

  public void setMaxDocumentSizeBytes(long maxDocumentSizeBytes) {
    this.maxDocumentSizeBytes = maxDocumentSizeBytes;
  }

  public int getRateLimitRequestsPerMinute() {
    return rateLimitRequestsPerMinute;
  }

  public void setRateLimitRequestsPerMinute(int rateLimitRequestsPerMinute) {
    this.rateLimitRequestsPerMinute = rateLimitRequestsPerMinute;
  }

  public int getConnectTimeoutMs() {
    return connectTimeoutMs;
  }

  public void setConnectTimeoutMs(int connectTimeoutMs) {
    this.connectTimeoutMs = connectTimeoutMs;
  }

  public int getReadTimeoutMs() {
    return readTimeoutMs;
  }

  public void setReadTimeoutMs(int readTimeoutMs) {
    this.readTimeoutMs = readTimeoutMs;
  }

  public boolean isAppIdConfigured() {
    return has(appId);
  }

  public boolean isAppSecretConfigured() {
    return has(appSecret);
  }

  public boolean isEmbeddedSignupConfigIdConfigured() {
    return has(embeddedSignupConfigId);
  }

  public boolean isWebhookVerifyTokenConfigured() {
    return has(webhookVerifyToken);
  }

  public boolean isWebhookConfigured() {
    return isAppSecretConfigured() && isWebhookVerifyTokenConfigured();
  }

  public String getTokenEncryptionKeyStatus() {
    if (!has(tokenEncryptionKey)) {
      return "MISSING";
    }
    try {
      byte[] decoded = Base64.getDecoder().decode(tokenEncryptionKey.trim());
      return decoded.length == 32 ? "CONFIGURED" : "INVALID_FORMAT";
    } catch (IllegalArgumentException ex) {
      return "INVALID_FORMAT";
    }
  }

  public boolean isTokenEncryptionKeyValid() {
    return "CONFIGURED".equals(getTokenEncryptionKeyStatus());
  }

  public boolean isPlatformConfigured() {
    return isAppIdConfigured() && isAppSecretConfigured() && isTokenEncryptionKeyValid();
  }

  public boolean isEmbeddedSignupEnabled() {
    return isPlatformConfigured() && isEmbeddedSignupConfigIdConfigured();
  }

  public boolean isConfigured() {
    return isPlatformConfigured();
  }

  public boolean isEmbeddedSignupBrowserReady() {
    return isEmbeddedSignupEnabled();
  }

  public String getGraphApiVersion() {
    if (apiUrl == null || apiUrl.isBlank()) {
      return "v24.0";
    }
    String normalized = apiUrl.replaceAll("/+$", "");
    int idx = normalized.lastIndexOf('/');
    if (idx >= 0 && idx < normalized.length() - 1) {
      String segment = normalized.substring(idx + 1);
      if (segment.startsWith("v")) {
        return segment;
      }
    }
    return "v24.0";
  }

  private static boolean has(String s) {
    return s != null && !s.isBlank();
  }
}
