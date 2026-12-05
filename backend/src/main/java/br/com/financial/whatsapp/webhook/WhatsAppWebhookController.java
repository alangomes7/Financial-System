package br.com.financial.whatsapp.webhook;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import br.com.financial.whatsapp.entity.WhatsAppWebhookEventEntity;
import br.com.financial.whatsapp.repository.WhatsAppWebhookEventRepository;
import br.com.financial.whatsapp.security.WhatsAppWebhookSignatureVerifier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController("tenantWhatsAppWebhookController")
@RequestMapping({"/api/v1/whatsapp/webhook", "/api/whatsapp/webhook"})
public class WhatsAppWebhookController {

  private final WhatsAppProperties properties;
  private final WhatsAppWebhookSignatureVerifier signatureVerifier;
  private final WhatsAppWebhookEventRepository eventRepository;
  private final WhatsAppWebhookProcessor processor;

  public WhatsAppWebhookController(
      WhatsAppProperties properties,
      WhatsAppWebhookSignatureVerifier signatureVerifier,
      WhatsAppWebhookEventRepository eventRepository,
      WhatsAppWebhookProcessor processor) {
    this.properties = properties;
    this.signatureVerifier = signatureVerifier;
    this.eventRepository = eventRepository;
    this.processor = processor;
  }

  @GetMapping
  public ResponseEntity<String> verify(
      @RequestParam(name = "hub.mode", required = false) String mode,
      @RequestParam(name = "hub.verify_token", required = false) String verifyToken,
      @RequestParam(name = "hub.challenge", required = false) String challenge) {
    String configured = properties.getWebhookVerifyToken();
    if ("subscribe".equals(mode)
        && configured != null
        && !configured.isBlank()
        && verifyToken != null
        && MessageDigest.isEqual(
            verifyToken.getBytes(StandardCharsets.UTF_8),
            configured.getBytes(StandardCharsets.UTF_8))) {
      return ResponseEntity.ok(challenge);
    }
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Invalid verification token");
  }

  @PostMapping
  public ResponseEntity<Void> receive(
      @RequestHeader(name = "X-Hub-Signature-256", required = false) String signatureHeader,
      @RequestBody byte[] rawBody) {
    if (!signatureVerifier.isValid(rawBody, signatureHeader)) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    String eventKey = HexFormat.of().formatHex(sha256(rawBody));
    if (eventRepository.existsByEventKey(eventKey)) {
      return ResponseEntity.ok().build();
    }

    WhatsAppWebhookEventEntity event = new WhatsAppWebhookEventEntity();
    event.setEventKey(eventKey);
    event.setPayload(new String(rawBody, StandardCharsets.UTF_8));

    try {
      WhatsAppWebhookEventEntity saved = eventRepository.saveAndFlush(event);
      processor.processAsync(saved.getId());
    } catch (DataIntegrityViolationException duplicate) {
      return ResponseEntity.ok().build();
    }
    return ResponseEntity.ok().build();
  }

  private static byte[] sha256(byte[] value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }
}
