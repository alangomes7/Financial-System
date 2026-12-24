package br.com.financial.config;

import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.regex.Pattern;

/**
 * Logback layout that redacts bearer tokens, desktop API tokens, passwords, and provider secrets
 * before log lines are written to console or file.
 */
public class SensitiveDataMaskingLayout extends PatternLayout {

  private static final Pattern BEARER_PATTERN =
      Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+");

  private static final Pattern HEADER_TOKEN_PATTERN =
      Pattern.compile("(?i)(X-Desktop-Token\\s*[:=]\\s*)[^\\s,;\"']+");

  private static final Pattern JSON_SECRET_PATTERN =
      Pattern.compile(
          "(?i)(\"(?:password|currentPassword|newPassword|confirmPassword|passwordHash|password_hash|accountPassword|accessToken|refreshToken|encryptedAccessToken|jwtSecret|apiToken|appSecret|APP_ADMIN_BOOTSTRAP_PASSWORD)\"\\s*:\\s*\")([^\"]*)(\")");

  private static final Pattern KV_SECRET_PATTERN =
      Pattern.compile(
          "(?i)((?:password|currentPassword|newPassword|confirmPassword|passwordHash|password_hash|accountPassword|accessToken|refreshToken|jwtSecret|apiToken|appSecret|APP_ADMIN_BOOTSTRAP_PASSWORD)\\s*[=:]\\s*)([^\\s,;\"']+)");

  @Override
  public String doLayout(ILoggingEvent event) {
    return maskSensitiveData(super.doLayout(event));
  }

  public static String maskSensitiveData(String message) {
    if (message == null || message.isEmpty()) {
      return message;
    }
    String masked = BEARER_PATTERN.matcher(message).replaceAll("$1[REDACTED]");
    masked = HEADER_TOKEN_PATTERN.matcher(masked).replaceAll("$1[REDACTED]");
    masked = JSON_SECRET_PATTERN.matcher(masked).replaceAll("$1[REDACTED]$3");
    masked = KV_SECRET_PATTERN.matcher(masked).replaceAll("$1[REDACTED]");
    return masked;
  }
}
