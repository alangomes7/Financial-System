package br.com.financial.desktop.dto;

import java.time.Instant;
import java.util.Map;

public record BackupManifest(
    String productName,
    String appVersion,
    String schemaVersion,
    Instant createdAt,
    String sha256,
    Map<String, Long> tableCounts) {}
