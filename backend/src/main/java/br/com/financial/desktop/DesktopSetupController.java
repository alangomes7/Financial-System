package br.com.financial.desktop;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.desktop.dto.DesktopSetupStatusResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("desktop")
@RestController
@RequestMapping("/api/desktop/setup")
@RequiredArgsConstructor
public class DesktopSetupController {

  private final DesktopSetupService desktopSetupService;

  @GetMapping("/status")
  public ResponseEntity<DesktopSetupStatusResponse> status() {
    return ResponseEntity.ok(desktopSetupService.getStatus());
  }

  @PostMapping("/initialize")
  public ResponseEntity<AuthTokenResponse> initialize(
      @Valid @RequestBody DesktopFirstRunSetupRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(desktopSetupService.initialize(request));
  }
}
