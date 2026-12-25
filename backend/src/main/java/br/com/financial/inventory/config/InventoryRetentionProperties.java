package br.com.financial.inventory.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.inventory.retention")
public class InventoryRetentionProperties {

  private boolean cleanupEnabled = true;
  private String cleanupCron = "0 30 2 * * *";
  private int paidTransactionCleanupMonths = 6;
  private int reportRetentionMonths = 24;
}
