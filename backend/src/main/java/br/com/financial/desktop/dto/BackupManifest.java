package br.com.financial.desktop.dto;

import java.time.Instant;
import java.util.Map;

public record BackupManifest(
    String productName,
    String appVersion,
    String schemaVersion,
    Instant createdAt,
    String sha256,
    Map<String, Long> tableCounts,
    int formatVersion,
    boolean encrypted,
    int attachmentCount) {

  public BackupManifest(
      String productName,
      String appVersion,
      String schemaVersion,
      Instant createdAt,
      String sha256,
      Map<String, Long> tableCounts) {
    this(productName, appVersion, schemaVersion, createdAt, sha256, tableCounts, 1, false, 0);
  }
}
