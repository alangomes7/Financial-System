package br.com.financial.whatsapp.controller;

import br.com.financial.auth.PrincipalResolver;
import br.com.financial.whatsapp.dto.AdminWhatsAppPlatformStatusResponse;
import br.com.financial.whatsapp.service.WhatsAppIntegrationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/platform/whatsapp")
@PreAuthorize("hasRole('SYSTEM_ADMINISTRATOR')")
public class AdminWhatsAppController {

  private final PrincipalResolver principalResolver;
  private final WhatsAppIntegrationService integrationService;

  public AdminWhatsAppController(
      PrincipalResolver principalResolver, WhatsAppIntegrationService integrationService) {
    this.principalResolver = principalResolver;
    this.integrationService = integrationService;
  }

  @GetMapping("/status")
  public ResponseEntity<AdminWhatsAppPlatformStatusResponse> getPlatformStatus(
      Authentication authentication) {
    principalResolver.requireSystemAdmin(authentication);
    return ResponseEntity.ok(integrationService.getPlatformProviderStatus());
  }
}
