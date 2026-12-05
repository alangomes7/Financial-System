package br.com.financial.notification;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/webhooks/whatsapp")
public class WhatsAppWebhookController {

  private final WhatsAppProperties properties;
  private final ReminderService reminderService;
  private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

  public WhatsAppWebhookController(WhatsAppProperties properties, ReminderService reminderService) {
    this.properties = properties;
    this.reminderService = reminderService;
  }

  @GetMapping
  public ResponseEntity<String> verifyWebhook(
      @RequestParam(name = "hub.mode", required = false) String mode,
      @RequestParam(name = "hub.verify_token", required = false) String verifyToken,
      @RequestParam(name = "hub.challenge", required = false) String challenge) {
    if (!properties.isWebhookVerificationConfigured()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
          .body("WHATSAPP_WEBHOOK_VERIFY_TOKEN not configured");
    }
    if ("subscribe".equals(mode)
        && verifyToken != null
        && MessageDigest.isEqual(
            verifyToken.getBytes(StandardCharsets.UTF_8),
            properties.getWebhookVerifyToken().getBytes(StandardCharsets.UTF_8))
        && challenge != null) {
      return ResponseEntity.ok(challenge);
    }
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Invalid verify token");
  }

  @PostMapping
  public ResponseEntity<Void> receiveWebhook(
      @RequestHeader(name = "X-Hub-Signature-256", required = false) String signatureHeader,
      @RequestBody(required = false) byte[] rawBody) {
    if (!properties.isWebhookSignatureConfigured()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }
    if (rawBody == null || !isValidSignature(rawBody, signatureHeader)) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    String payload = new String(rawBody, StandardCharsets.UTF_8);
    if (payload.isBlank()) {
      return ResponseEntity.ok().build();
    }

    Map<String, Object> root = jsonParser.parseMap(payload);
    Object entriesObj = root.get("entry");
    if (entriesObj instanceof List<?> entries) {
      for (Object entryObj : entries) {
        if (!(entryObj instanceof Map<?, ?> entry)) continue;
        Object changesObj = entry.get("changes");
        if (!(changesObj instanceof List<?> changes)) continue;
        for (Object changeObj : changes) {
          if (!(changeObj instanceof Map<?, ?> change)) continue;
          Object valueObj = change.get("value");
          if (!(valueObj instanceof Map<?, ?> value)) continue;
          Object statusesObj = value.get("statuses");
          if (!(statusesObj instanceof List<?> statuses)) continue;
          for (Object statusObj : statuses) {
            if (!(statusObj instanceof Map<?, ?> statusMap)) continue;
            String messageId = asString(statusMap.get("id"));
            String status = asString(statusMap.get("status"));
            String error = extractStatusError(statusMap.get("errors"));
            reminderService.applyWhatsAppWebhookStatus(messageId, status, error);
          }
        }
      }
    }
    return ResponseEntity.ok().build();
  }

  private boolean isValidSignature(byte[] rawBody, String signatureHeader) {
    if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
      return false;
    }
    String expectedHex = signatureHeader.substring("sha256=".length());
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      SecretKeySpec keySpec =
          new SecretKeySpec(
              properties.getAppSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
      mac.init(keySpec);
      byte[] computed = mac.doFinal(rawBody);
      String computedHex = HexFormat.of().formatHex(computed);
      return MessageDigest.isEqual(
          computedHex.getBytes(StandardCharsets.UTF_8),
          expectedHex.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
      return false;
    }
  }

  private static String extractStatusError(Object errorsObj) {
    if (errorsObj instanceof List<?> errors && !errors.isEmpty()) {
      Object first = errors.getFirst();
      if (first instanceof Map<?, ?> errMap) {
        String title = asString(errMap.get("title"));
        String message = asString(errMap.get("message"));
        if (title != null && message != null) {
          return title + ": " + message;
        }
        return message != null ? message : title;
      }
    }
    return null;
  }

  private static String asString(Object value) {
    return value == null ? null : String.valueOf(value);
  }
}
