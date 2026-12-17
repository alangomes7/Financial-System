package br.com.financial.desktop;

import br.com.financial.common.exception.ForbiddenException;
import br.com.financial.config.DesktopProperties;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Profile("desktop")
@RestController
@RequestMapping("/api/desktop")
@RequiredArgsConstructor
public class DesktopLifecycleController {

  private final DesktopProperties desktopProperties;
  private final ConfigurableApplicationContext applicationContext;

  @GetMapping("/status")
  public ResponseEntity<Map<String, String>> status() {
    return ResponseEntity.ok(
        Map.of(
            "edition", "DESKTOP",
            "status", "UP",
            "database", "SQLITE"));
  }

  @PostMapping("/shutdown")
  public ResponseEntity<Map<String, String>> shutdown() {
    if (!desktopProperties.isAllowShutdownEndpoint()
        || !StringUtils.hasText(desktopProperties.getApiToken())) {
      throw new ForbiddenException("Desktop shutdown endpoint is disabled");
    }

    Thread shutdownThread =
        new Thread(
            () -> {
              try {
                Thread.sleep(100);
              } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
              }
              log.info("Initiating graceful desktop backend shutdown");
              int exitCode = SpringApplication.exit(applicationContext, () -> 0);
              if (desktopProperties.isExitJvmOnShutdown()) {
                System.exit(exitCode);
              }
            },
            "desktop-shutdown");
    shutdownThread.setDaemon(false);
    shutdownThread.start();

    return ResponseEntity.accepted().body(Map.of("status", "SHUTTING_DOWN"));
  }
}
