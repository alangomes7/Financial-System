package br.com.financial.whatsapp.client;

import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class WhatsAppClient {

  public static final String PROVIDER_NAME = "WHATSAPP_CLOUD";

  private final WhatsAppProperties whatsAppProperties;
  private final ObjectMapper objectMapper;

  public NotificationResult sendTextMessage(
      String phoneNumberId, String accessToken, String recipientPhone, String body) {
    String normalizedPhone = normalizeAndValidatePhone(recipientPhone);
    if (normalizedPhone == null) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "Invalid WhatsApp recipient phone number", null);
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", normalizedPhone);
    payload.put("type", "text");
    payload.put("text", Map.of("preview_url", false, "body", body));

    return dispatchMessagePayload(phoneNumberId, accessToken, payload);
  }

  public NotificationResult sendDocumentMessage(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String documentUrl,
      String fileName,
      String caption) {
    String normalizedPhone = normalizeAndValidatePhone(recipientPhone);
    if (normalizedPhone == null) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "Invalid WhatsApp recipient phone number", null);
    }

    Map<String, Object> document = new LinkedHashMap<>();
    document.put("link", documentUrl);
    if (StringUtils.hasText(fileName)) {
      document.put("filename", fileName);
    }
    if (StringUtils.hasText(caption)) {
      document.put("caption", caption);
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", normalizedPhone);
    payload.put("type", "document");
    payload.put("document", document);

    return dispatchMessagePayload(phoneNumberId, accessToken, payload);
  }

  public NotificationResult sendImageMessage(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String imageUrl,
      String caption) {
    String normalizedPhone = normalizeAndValidatePhone(recipientPhone);
    if (normalizedPhone == null) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "Invalid WhatsApp recipient phone number", null);
    }

    Map<String, Object> image = new LinkedHashMap<>();
    image.put("link", imageUrl);
    if (StringUtils.hasText(caption)) {
      image.put("caption", caption);
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", normalizedPhone);
    payload.put("type", "image");
    payload.put("image", image);

    return dispatchMessagePayload(phoneNumberId, accessToken, payload);
  }

  public NotificationResult sendDocumentMessageByMediaId(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String mediaId,
      String fileName,
      String caption) {
    String normalizedPhone = normalizeAndValidatePhone(recipientPhone);
    if (normalizedPhone == null) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "Invalid WhatsApp recipient phone number", null);
    }

    Map<String, Object> document = new LinkedHashMap<>();
    document.put("id", mediaId);
    if (StringUtils.hasText(fileName)) {
      document.put("filename", fileName);
    }
    if (StringUtils.hasText(caption)) {
      document.put("caption", caption);
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", normalizedPhone);
    payload.put("type", "document");
    payload.put("document", document);

    return dispatchMessagePayload(phoneNumberId, accessToken, payload);
  }

  public NotificationResult sendImageMessageByMediaId(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String mediaId,
      String caption) {
    String normalizedPhone = normalizeAndValidatePhone(recipientPhone);
    if (normalizedPhone == null) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "Invalid WhatsApp recipient phone number", null);
    }

    Map<String, Object> image = new LinkedHashMap<>();
    image.put("id", mediaId);
    if (StringUtils.hasText(caption)) {
      image.put("caption", caption);
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", normalizedPhone);
    payload.put("type", "image");
    payload.put("image", image);

    return dispatchMessagePayload(phoneNumberId, accessToken, payload);
  }

  public String uploadMedia(
      String phoneNumberId,
      String accessToken,
      String fileName,
      String contentType,
      byte[] bytes) {
    String uri = "/" + whatsAppProperties.getApiVersion() + "/" + phoneNumberId + "/media";
    MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
    body.add("messaging_product", "whatsapp");

    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.parseMediaType(contentType));
    ByteArrayResource resource =
        new ByteArrayResource(bytes) {
          @Override
          public String getFilename() {
            return StringUtils.hasText(fileName) ? fileName : "attachment";
          }
        };
    body.add("file", new HttpEntity<>(resource, fileHeaders));

    RestClient client = RestClient.builder().baseUrl(whatsAppProperties.getApiBaseUrl()).build();
    String responseBody =
        client
            .post()
            .uri(uri)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body(body)
            .retrieve()
            .body(String.class);

    try {
      JsonNode root = objectMapper.readTree(responseBody);
      JsonNode idNode = root.path("id");
      if (idNode.isString() && StringUtils.hasText(idNode.asString())) {
        return idNode.asString();
      }
      throw new IllegalStateException("WhatsApp media upload response missing media id");
    } catch (RuntimeException ex) {
      throw new IllegalStateException("Failed to parse WhatsApp media upload response", ex);
    }
  }

  public NotificationResult sendTemplateMessage(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String templateName,
      String languageCode,
      List<String> bodyParameters) {
    String normalizedPhone = normalizeAndValidatePhone(recipientPhone);
    if (normalizedPhone == null) {
      return NotificationResult.failedPermanent(
          PROVIDER_NAME, "Invalid WhatsApp recipient phone number", null);
    }

    Map<String, Object> template = new LinkedHashMap<>();
    template.put("name", templateName);
    template.put("language", Map.of("code", languageCode));
    if (bodyParameters != null && !bodyParameters.isEmpty()) {
      List<Map<String, String>> parameters =
          bodyParameters.stream().map(param -> Map.of("type", "text", "text", param)).toList();
      template.put(
          "components", List.of(Map.of("type", "body", "parameters", parameters)));
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("to", normalizedPhone);
    payload.put("type", "template");
    payload.put("template", template);

    return dispatchMessagePayload(phoneNumberId, accessToken, payload);
  }

  private NotificationResult dispatchMessagePayload(
      String phoneNumberId, String accessToken, Map<String, Object> payload) {
    String uri = "/" + whatsAppProperties.getApiVersion() + "/" + phoneNumberId + "/messages";
    try {
      String jsonBody = objectMapper.writeValueAsString(payload);
      RestClient client = RestClient.builder().baseUrl(whatsAppProperties.getApiBaseUrl()).build();
      String responseBody =
          client
              .post()
              .uri(uri)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .contentType(MediaType.APPLICATION_JSON)
              .body(jsonBody)
              .retrieve()
              .body(String.class);

      String messageId = extractExternalMessageId(responseBody);
      if (!StringUtils.hasText(messageId)) {
        return NotificationResult.failedTemporary(
            PROVIDER_NAME, "Missing message ID in WhatsApp API response", responseBody);
      }
      return NotificationResult.sent(PROVIDER_NAME, messageId, responseBody);
    } catch (RestClientResponseException ex) {
      int statusCode = ex.getStatusCode().value();
      String responseBody = ex.getResponseBodyAsString();
      boolean retryable = statusCode == 429 || ex.getStatusCode().is5xxServerError();
      String errorMessage = "WhatsApp API error HTTP " + statusCode;
      log.warn("WhatsApp API error status={} phoneNumberId={}", statusCode, phoneNumberId);
      return retryable
          ? NotificationResult.failedTemporary(PROVIDER_NAME, errorMessage, responseBody)
          : NotificationResult.failedPermanent(PROVIDER_NAME, errorMessage, responseBody);
    } catch (ResourceAccessException ex) {
      log.warn("WhatsApp API connection/timeout error for phoneNumberId={}", phoneNumberId);
      return NotificationResult.failedTemporary(
          PROVIDER_NAME, "WhatsApp API network timeout or connection error", null);
    } catch (RuntimeException ex) {
      log.error("Unexpected WhatsApp client error for phoneNumberId={}", phoneNumberId, ex);
      return NotificationResult.failedTemporary(
          PROVIDER_NAME, "Unexpected error dispatching WhatsApp message", null);
    }
  }

  private String extractExternalMessageId(String responseBody) {
    if (!StringUtils.hasText(responseBody)) {
      return null;
    }
    try {
      JsonNode root = objectMapper.readTree(responseBody);
      JsonNode messages = root.path("messages");
      if (messages.isArray() && !messages.isEmpty()) {
        JsonNode idNode = messages.get(0).path("id");
        return idNode.isString() ? idNode.asString() : null;
      }
      return null;
    } catch (RuntimeException ex) {
      return null;
    }
  }

  public static String normalizeAndValidatePhone(String rawPhone) {
    if (!StringUtils.hasText(rawPhone)) {
      return null;
    }
    String digits = rawPhone.replaceAll("\\D", "");
    if (digits.length() < 10 || digits.length() > 15) {
      return null;
    }
    return digits;
  }
}
