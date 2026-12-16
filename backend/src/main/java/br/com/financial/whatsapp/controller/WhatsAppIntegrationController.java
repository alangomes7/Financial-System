package br.com.financial.whatsapp.controller;

import br.com.financial.whatsapp.dto.ConnectWhatsAppRequest;
import br.com.financial.whatsapp.dto.RotateWhatsAppTokenRequest;
import br.com.financial.whatsapp.dto.WhatsAppIntegrationResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupInstructionsResponse;
import br.com.financial.whatsapp.service.WhatsAppIntegrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/whatsapp")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class WhatsAppIntegrationController {

  private final WhatsAppIntegrationService whatsAppIntegrationService;

  @GetMapping("/integration")
  public ResponseEntity<WhatsAppIntegrationResponse> getIntegration() {
    return ResponseEntity.ok(whatsAppIntegrationService.getIntegration());
  }

  @PutMapping("/integration")
  public ResponseEntity<WhatsAppIntegrationResponse> connectOrUpdateIntegration(
      @Valid @RequestBody ConnectWhatsAppRequest request) {
    return ResponseEntity.ok(whatsAppIntegrationService.connectOrUpdateIntegration(request));
  }

  @PostMapping("/integration/embedded-signup")
  public ResponseEntity<WhatsAppIntegrationResponse> completeEmbeddedSignup(
      @Valid @RequestBody ConnectWhatsAppRequest request) {
    return ResponseEntity.ok(whatsAppIntegrationService.completeEmbeddedSignup(request));
  }

  @PostMapping("/integration/rotate-token")
  public ResponseEntity<WhatsAppIntegrationResponse> rotateToken(
      @Valid @RequestBody RotateWhatsAppTokenRequest request) {
    return ResponseEntity.ok(whatsAppIntegrationService.rotateToken(request));
  }

  @PostMapping("/integration/disconnect")
  public ResponseEntity<WhatsAppIntegrationResponse> disconnect() {
    return ResponseEntity.ok(whatsAppIntegrationService.disconnect());
  }

  @GetMapping("/setup-instructions")
  public ResponseEntity<WhatsAppSetupInstructionsResponse> getSetupInstructions() {
    return ResponseEntity.ok(whatsAppIntegrationService.getSetupInstructions());
  }
}
