package br.com.financial.whatsapp.controller;

import br.com.financial.whatsapp.service.WhatsAppWebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/webhooks/whatsapp")
@RequiredArgsConstructor
public class WhatsAppWebhookController {

  private final WhatsAppWebhookService whatsAppWebhookService;

  @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
  public ResponseEntity<String> verifyWebhook(
      @RequestParam(name = "hub.mode", required = false) String mode,
      @RequestParam(name = "hub.verify_token", required = false) String verifyToken,
      @RequestParam(name = "hub.challenge", required = false) String challenge) {
    return ResponseEntity.ok(
        whatsAppWebhookService.verifyWebhook(mode, verifyToken, challenge));
  }

  @PostMapping
  public ResponseEntity<Void> receiveWebhook(
      @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature,
      @RequestBody String rawPayload) {
    whatsAppWebhookService.processWebhookEvent(signature, rawPayload);
    return ResponseEntity.ok().build();
  }
}
