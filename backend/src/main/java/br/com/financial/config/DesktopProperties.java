package br.com.financial.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.desktop")
public class DesktopProperties {

  private boolean enabled = false;
  private String apiToken = "";
  private boolean allowShutdownEndpoint = false;
  private boolean exitJvmOnShutdown = true;
  private String appVersion = "0.1.0";
  private String backupsDir = "";
}
