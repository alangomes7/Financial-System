package br.com.financial.notification;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class WhatsAppCloudApiClient implements WhatsAppClient {

  private final WhatsAppProperties properties;
  private final RestClient restClient;

  @Autowired
  public WhatsAppCloudApiClient(WhatsAppProperties properties) {
    this(properties, RestClient.create());
  }

  WhatsAppCloudApiClient(WhatsAppProperties properties, RestClient restClient) {
    this.properties = properties;
    this.restClient = restClient;
  }

  @Override
  public boolean isConfigured() {
    return properties.isConfigured();
  }

  @Override
  public WhatsAppSendResult sendTextMessage(String recipientPhone, String messageText) {
    requireConfigured();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("messaging_product", "whatsapp");
    body.put("recipient_type", "individual");
    body.put("to", recipientPhone);
    body.put("type", "text");
    body.put("text", Map.of("preview_url", false, "body", messageText));
    return postMessage(body);
  }

  @Override
  public WhatsAppMediaUploadResult uploadMedia(
      String filename, String contentType, byte[] content) {
    requireConfigured();
    String url = basePath() + "/media";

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
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getAccessToken())
              .contentType(MediaType.MULTIPART_FORM_DATA)
              .body(form)
              .retrieve()
              .body(Map.class);

      String mediaId = response == null ? null : stringValue(response.get("id"));
      if (mediaId == null || mediaId.isBlank()) {
        throw new WhatsAppDeliveryException(
            "WhatsApp Cloud API não retornou media id após envio do anexo.");
      }
      return new WhatsAppMediaUploadResult(mediaId, response.toString());
    } catch (RestClientResponseException ex) {
      throw new WhatsAppDeliveryException(
          "Falha ao enviar mídia para WhatsApp Cloud API (HTTP "
              + ex.getStatusCode().value()
              + "): "
              + safeBody(ex.getResponseBodyAsString()),
          ex);
    } catch (RestClientException ex) {
      throw new WhatsAppDeliveryException(
          "Erro de comunicação ao enviar mídia para WhatsApp Cloud API: " + ex.getMessage(), ex);
    }
  }

  @Override
  public WhatsAppSendResult sendMediaMessage(
      String recipientPhone, String mediaId, String contentType, String filename, String caption) {
    requireConfigured();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("messaging_product", "whatsapp");
    body.put("recipient_type", "individual");
    body.put("to", recipientPhone);

    boolean isImage = contentType != null && contentType.startsWith("image/");
    if (isImage) {
      body.put("type", "image");
      Map<String, Object> image = new LinkedHashMap<>();
      image.put("id", mediaId);
      if (caption != null && !caption.isBlank()) {
        image.put("caption", caption);
      }
      body.put("image", image);
    } else {
      body.put("type", "document");
      Map<String, Object> document = new LinkedHashMap<>();
      document.put("id", mediaId);
      if (filename != null && !filename.isBlank()) {
        document.put("filename", filename);
      }
      if (caption != null && !caption.isBlank()) {
        document.put("caption", caption);
      }
      body.put("document", document);
    }
    return postMessage(body);
  }

  private WhatsAppSendResult postMessage(Map<String, Object> body) {
    String url = basePath() + "/messages";
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> response =
          restClient
              .post()
              .uri(url)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getAccessToken())
              .contentType(MediaType.APPLICATION_JSON)
              .body(body)
              .retrieve()
              .body(Map.class);

      String messageId = extractMessageId(response);
      if (messageId == null || messageId.isBlank()) {
        throw new WhatsAppDeliveryException(
            "WhatsApp Cloud API não retornou o identificador da mensagem enviada.");
      }
      return new WhatsAppSendResult(messageId, response == null ? "" : response.toString());
    } catch (RestClientResponseException ex) {
      throw new WhatsAppDeliveryException(
          "Falha no envio via WhatsApp Cloud API (HTTP "
              + ex.getStatusCode().value()
              + "): "
              + safeBody(ex.getResponseBodyAsString()),
          ex);
    } catch (RestClientException ex) {
      throw new WhatsAppDeliveryException(
          "Erro de comunicação com WhatsApp Cloud API: " + ex.getMessage(), ex);
    }
  }

  private void requireConfigured() {
    if (!properties.isConfigured()) {
      throw new WhatsAppNotConfiguredException(
          "Integração WhatsApp Business Cloud API não configurada. Defina as variáveis de ambiente WHATSAPP_API_URL, WHATSAPP_ACCESS_TOKEN e WHATSAPP_PHONE_NUMBER_ID.");
    }
  }

  private String basePath() {
    String apiUrl = properties.getApiUrl().replaceAll("/+$", "");
    return apiUrl + "/" + properties.getPhoneNumberId().trim();
  }

  private static String extractMessageId(Map<String, Object> response) {
    if (response == null) {
      return null;
    }
    Object messagesObj = response.get("messages");
    if (messagesObj instanceof List<?> messages && !messages.isEmpty()) {
      Object first = messages.getFirst();
      if (first instanceof Map<?, ?> map) {
        return stringValue(map.get("id"));
      }
    }
    return null;
  }

  private static String stringValue(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private static String safeBody(String body) {
    if (body == null || body.isBlank()) {
      return "sem detalhes";
    }
    String normalized = body.replaceAll("\\s+", " ").trim();
    return normalized.length() > 400 ? normalized.substring(0, 400) : normalized;
  }
}
