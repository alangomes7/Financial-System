package br.com.financial.desktop.dto;

import java.time.Instant;

public record BackupScheduleConfig(
    boolean enabled,
    String frequency,
    String destinationDir,
    int retentionCount,
    Instant lastAutoBackupAt,
    String lastStatus,
    String lastError) {

  public static BackupScheduleConfig defaults() {
    return new BackupScheduleConfig(false, "DAILY", null, 7, null, null, null);
  }
}
