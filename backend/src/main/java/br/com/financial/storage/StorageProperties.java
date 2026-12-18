package br.com.financial.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

  private String provider = "local";
  private String localBaseDir = "./data/storage";
  private long maxFileSizeBytes = 512_000L;
  private long maxReminderAttachmentSizeBytes = 10_485_760L;
  private int maxReminderAttachments = 5;
  private boolean orphanCleanupEnabled = true;
  private long orphanCleanupIntervalMs = 86_400_000L;
  private long orphanGracePeriodHours = 24L;
}
