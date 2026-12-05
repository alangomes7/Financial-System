package br.com.financial.whatsapp.client;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import java.io.EOFException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class WhatsAppCloudClient {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppCloudClient.class);

  private final WhatsAppProperties properties;
  private final RestClient restClient;

  @Autowired
  public WhatsAppCloudClient(WhatsAppProperties properties) {
    this(properties, buildDefaultRestClient(properties));
  }

  public WhatsAppCloudClient(WhatsAppProperties properties, RestClient restClient) {
    this.properties = properties;
    this.restClient = restClient;
  }

  private static RestClient buildDefaultRestClient(WhatsAppProperties properties) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Math.max(500, properties.getConnectTimeoutMs()));
    factory.setReadTimeout(Math.max(1000, properties.getReadTimeoutMs()));
    return RestClient.builder().requestFactory(factory).build();
  }

  public TokenExchangeResult exchangeAuthorizationCode(String code, String redirectUriOverride) {
    String effectiveRedirect =
        (redirectUriOverride != null && !redirectUriOverride.isBlank())
            ? redirectUriOverride.trim()
            : properties.getRedirectUri();

    UriComponentsBuilder uriBuilder =
        UriComponentsBuilder.fromUriString(baseApiUrl() + "/oauth/access_token")
            .queryParam("client_id", properties.getAppId())
            .queryParam("client_secret", properties.getAppSecret())
            .queryParam("code", code);
    if (effectiveRedirect != null && !effectiveRedirect.isBlank()) {
      uriBuilder.queryParam("redirect_uri", effectiveRedirect);
    }

    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient.get().uri(uriBuilder.build().toUri()).retrieve().body(Map.class);
      String accessToken = response == null ? null : stringValue(response.get("access_token"));
      if (accessToken == null || accessToken.isBlank()) {
        throw new WhatsAppCloudException(
            "Meta authorization code exchange did not return an access_token.", false, false, 502);
      }
      Instant expiresAt = null;
      if (response.get("expires_in") instanceof Number num && num.longValue() > 0) {
        expiresAt = Instant.now().plusSeconds(num.longValue());
      }
      return new TokenExchangeResult(accessToken, expiresAt);
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Meta OAuth token exchange failed", ex);
    } catch (RestClientException ex) {
      throw translateTransportException("Meta OAuth token exchange failed", ex, false);
    }
  }

  public PhoneNumberProfile fetchPhoneNumberInfo(String phoneNumberId, String accessToken) {
    String uri =
        UriComponentsBuilder.fromUriString(baseApiUrl() + "/" + phoneNumberId)
            .queryParam("fields", "display_phone_number,verified_name")
            .toUriString();
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .get()
              .uri(uri)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .retrieve()
              .body(Map.class);
      String displayPhone =
          response == null ? null : stringValue(response.get("display_phone_number"));
      String verifiedName = response == null ? null : stringValue(response.get("verified_name"));
      return new PhoneNumberProfile(displayPhone, verifiedName);
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Failed to fetch WhatsApp phone number profile from Meta", ex);
    } catch (RestClientException ex) {
      throw translateTransportException(
          "Failed to fetch WhatsApp phone number profile from Meta", ex, false);
    }
  }

  public BusinessAccountProfile fetchBusinessAccountInfo(
      String businessAccountId, String accessToken) {
    String uri =
        UriComponentsBuilder.fromUriString(baseApiUrl() + "/" + businessAccountId)
            .queryParam("fields", "id,name,account_review_status")
            .toUriString();
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .get()
              .uri(uri)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .retrieve()
              .body(Map.class);
      String id = response == null ? null : stringValue(response.get("id"));
      String name = response == null ? null : stringValue(response.get("name"));
      String status = response == null ? null : stringValue(response.get("account_review_status"));
      return new BusinessAccountProfile(id != null ? id : businessAccountId, name, status);
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Failed to fetch WhatsApp Business Account info from Meta", ex);
    } catch (RestClientException ex) {
      throw translateTransportException(
          "Failed to fetch WhatsApp Business Account info from Meta", ex, false);
    }
  }

  public void subscribeAppToWaba(String businessAccountId, String accessToken) {
    String uri = baseApiUrl() + "/" + businessAccountId + "/subscribed_apps";
    try {
      restClient
          .post()
          .uri(uri)
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Failed to subscribe app to WABA webhooks", ex);
    } catch (RestClientException ex) {
      throw translateTransportException("Failed to subscribe app to WABA webhooks", ex, false);
    }
  }

  public boolean isAppSubscribedToWaba(String businessAccountId, String accessToken) {
    String uri = baseApiUrl() + "/" + businessAccountId + "/subscribed_apps";
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .get()
              .uri(uri)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .retrieve()
              .body(Map.class);
      Object data = response == null ? null : response.get("data");
      return data instanceof List<?> list && !list.isEmpty();
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Failed to verify WABA webhook subscription", ex);
    } catch (RestClientException ex) {
      throw translateTransportException("Failed to verify WABA webhook subscription", ex, false);
    }
  }

  public String uploadMedia(
      String phoneNumberId,
      String accessToken,
      String filename,
      String contentType,
      byte[] content) {
    String url = baseApiUrl() + "/" + phoneNumberId + "/media";
    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.parseMediaType(contentType));
    ByteArrayResource resource =
        new ByteArrayResource(content) {
          @Override
          public String getFilename() {
            return filename;
          }
        };

    MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
    form.add("messaging_product", "whatsapp");
    form.add("type", contentType);
    form.add("file", new HttpEntity<>(resource, fileHeaders));

    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .post()
              .uri(url)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .contentType(MediaType.MULTIPART_FORM_DATA)
              .body(form)
              .retrieve()
              .body(Map.class);
      String mediaId = response == null ? null : stringValue(response.get("id"));
      if (mediaId == null || mediaId.isBlank()) {
        throw new WhatsAppCloudException(
            "Meta media upload did not return a media id.", true, false, 502);
      }
      return mediaId;
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Meta media upload failed", ex);
    } catch (RestClientException ex) {
      throw translateTransportException("Meta media upload failed", ex, false);
    }
  }

  public String sendTextMessage(
      String phoneNumberId, String accessToken, String recipientPhone, String bodyText) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", recipientPhone);
    payload.put("type", "text");
    payload.put("text", Map.of("preview_url", false, "body", bodyText));
    return postMessage(phoneNumberId, accessToken, payload);
  }

  public String sendDocumentMessage(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String mediaId,
      String filename,
      String caption) {
    Map<String, Object> document = new LinkedHashMap<>();
    document.put("id", mediaId);
    if (filename != null && !filename.isBlank()) {
      document.put("filename", filename);
    }
    if (caption != null && !caption.isBlank()) {
      document.put("caption", caption);
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", recipientPhone);
    payload.put("type", "document");
    payload.put("document", document);
    return postMessage(phoneNumberId, accessToken, payload);
  }

  public String sendImageMessage(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String mediaId,
      String caption) {
    Map<String, Object> image = new LinkedHashMap<>();
    image.put("id", mediaId);
    if (caption != null && !caption.isBlank()) {
      image.put("caption", caption);
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", recipientPhone);
    payload.put("type", "image");
    payload.put("image", image);
    return postMessage(phoneNumberId, accessToken, payload);
  }

  public String sendTemplateMessage(
      String phoneNumberId,
      String accessToken,
      String recipientPhone,
      String templateName,
      String languageCode,
      List<String> bodyParameters) {
    Map<String, Object> template = new LinkedHashMap<>();
    template.put("name", templateName);
    template.put("language", Map.of("code", languageCode));
    if (bodyParameters != null && !bodyParameters.isEmpty()) {
      List<Map<String, Object>> params = new ArrayList<>();
      for (String value : bodyParameters) {
        params.add(Map.of("type", "text", "text", value == null ? "" : value));
      }
      template.put("components", List.of(Map.of("type", "body", "parameters", params)));
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", recipientPhone);
    payload.put("type", "template");
    payload.put("template", template);
    return postMessage(phoneNumberId, accessToken, payload);
  }

  public List<MetaTemplateSummary> fetchTemplates(String businessAccountId, String accessToken) {
    String uri =
        UriComponentsBuilder.fromUriString(
                baseApiUrl() + "/" + businessAccountId + "/message_templates")
            .queryParam("fields", "id,name,language,status,category,components")
            .queryParam("limit", 100)
            .toUriString();
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .get()
              .uri(uri)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .retrieve()
              .body(Map.class);
      Object data = response == null ? null : response.get("data");
      if (!(data instanceof List<?> items)) {
        return List.of();
      }
      List<MetaTemplateSummary> result = new ArrayList<>();
      for (Object item : items) {
        if (item instanceof Map<?, ?> map) {
          String id = stringValue(map.get("id"));
          String name = stringValue(map.get("name"));
          String language = stringValue(map.get("language"));
          String category = stringValue(map.get("category"));
          WhatsAppTemplateStatus status = mapMetaTemplateStatus(stringValue(map.get("status")));
          String bodyPreview = extractBodyPreview(map.get("components"));
          int paramCount = countTemplatePlaceholders(bodyPreview);
          if (name != null && !name.isBlank() && language != null && !language.isBlank()) {
            result.add(
                new MetaTemplateSummary(
                    id,
                    name,
                    language,
                    status,
                    category == null || category.isBlank() ? "UTILITY" : category,
                    bodyPreview,
                    paramCount));
          }
        }
      }
      return result;
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Failed to fetch Meta message templates", ex);
    } catch (RestClientException ex) {
      throw translateTransportException("Failed to fetch Meta message templates", ex, false);
    }
  }

  private String postMessage(
      String phoneNumberId, String accessToken, Map<String, Object> payload) {
    String url = baseApiUrl() + "/" + phoneNumberId + "/messages";
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .post()
              .uri(url)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
              .contentType(MediaType.APPLICATION_JSON)
              .body(payload)
              .retrieve()
              .body(Map.class);
      String messageId = extractMessageId(response);
      if (messageId == null || messageId.isBlank()) {
        throw new WhatsAppCloudException(
            "Meta send API did not return a message id.", false, true, 502);
      }
      return messageId;
    } catch (RestClientResponseException ex) {
      throw translateHttpException("Meta send message failed", ex);
    } catch (RestClientException ex) {
      throw translateTransportException("Meta send message failed", ex, true);
    }
  }

  private WhatsAppCloudException translateHttpException(
      String prefix, RestClientResponseException ex) {
    int status = ex.getStatusCode().value();
    boolean isTransient = status == 429 || status >= 500;
    String body = safeBody(ex.getResponseBodyAsString());
    return new WhatsAppCloudException(
        prefix + " (HTTP " + status + "): " + body, isTransient, false, status, ex);
  }

  private WhatsAppCloudException translateTransportException(
      String prefix, RestClientException ex, boolean isSendRequest) {
    Throwable root = rootCause(ex);
    if (isSendRequest && (root instanceof SocketTimeoutException || root instanceof EOFException)) {
      return new WhatsAppCloudException(
          prefix + " (ambiguous timeout after dispatch): " + ex.getMessage(), false, true, 504, ex);
    }
    boolean isTransient =
        ex instanceof ResourceAccessException
            || root instanceof ConnectException
            || root instanceof UnknownHostException
            || root instanceof SocketTimeoutException;
    return new WhatsAppCloudException(prefix + ": " + ex.getMessage(), isTransient, false, 503, ex);
  }

  private String baseApiUrl() {
    String url = properties.getApiUrl();
    return (url == null || url.isBlank() ? "https://graph.facebook.com/v24.0" : url)
        .replaceAll("/+$", "");
  }

  private static Throwable rootCause(Throwable t) {
    Throwable cur = t;
    while (cur.getCause() != null && cur.getCause() != cur) {
      cur = cur.getCause();
    }
    return cur;
  }

  private static String extractMessageId(Map<String, Object> response) {
    if (response == null) {
      return null;
    }
    Object messagesObj = response.get("messages");
    if (messagesObj instanceof List<?> list && !list.isEmpty()) {
      Object first = list.getFirst();
      if (first instanceof Map<?, ?> map) {
        return stringValue(map.get("id"));
      }
    }
    return null;
  }

  private static WhatsAppTemplateStatus mapMetaTemplateStatus(String raw) {
    if (raw == null) {
      return WhatsAppTemplateStatus.PENDING;
    }
    return switch (raw.trim().toUpperCase(Locale.ROOT)) {
      case "APPROVED" -> WhatsAppTemplateStatus.APPROVED;
      case "REJECTED" -> WhatsAppTemplateStatus.REJECTED;
      case "PAUSED", "DISABLED" -> WhatsAppTemplateStatus.PAUSED;
      default -> WhatsAppTemplateStatus.PENDING;
    };
  }

  private static String extractBodyPreview(Object rawComponents) {
    if (!(rawComponents instanceof List<?> components)) {
      return null;
    }
    for (Object comp : components) {
      if (comp instanceof Map<?, ?> map) {
        String type = stringValue(map.get("type"));
        if ("BODY".equalsIgnoreCase(type)) {
          return stringValue(map.get("text"));
        }
      }
    }
    return null;
  }

  private static int countTemplatePlaceholders(String bodyPreview) {
    if (bodyPreview == null || bodyPreview.isBlank()) {
      return 0;
    }
    int max = 0;
    int idx = 0;
    while ((idx = bodyPreview.indexOf("{{", idx)) >= 0) {
      int end = bodyPreview.indexOf("}}", idx + 2);
      if (end < 0) {
        break;
      }
      String num = bodyPreview.substring(idx + 2, end).trim();
      try {
        max = Math.max(max, Integer.parseInt(num));
      } catch (NumberFormatException ignored) {
        // Non-numeric placeholder
      }
      idx = end + 2;
    }
    return max;
  }

  private static String stringValue(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private static String safeBody(String body) {
    if (body == null || body.isBlank()) {
      return "no details";
    }
    String normalized = body.replaceAll("\\s+", " ").trim();
    return normalized.length() > 400 ? normalized.substring(0, 400) : normalized;
  }

  public record TokenExchangeResult(String accessToken, Instant expiresAt) {}

  public record PhoneNumberProfile(String displayPhoneNumber, String verifiedName) {}

  public record BusinessAccountProfile(String id, String name, String accountReviewStatus) {}

  public record MetaTemplateSummary(
      String providerTemplateId,
      String templateName,
      String languageCode,
      WhatsAppTemplateStatus status,
      String category,
      String bodyPreview,
      int parameterCount) {}
}
