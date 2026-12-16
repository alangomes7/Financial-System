package br.com.financial.notification.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.notifications")
public class NotificationProperties {

  private String provider = "MOCK";
  private int maxRetries = 3;
  private long retryDelaySeconds = 60L;
  private boolean schedulerEnabled = true;
  private long pollIntervalMs = 30000L;
  private long automaticGenerationIntervalMs = 300000L;
}
