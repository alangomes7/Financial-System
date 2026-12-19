package br.com.financial.desktop.dto;

import java.time.Instant;
import java.util.Map;

public record BackupInfoResponse(
    String fileName,
    String filePath,
    long fileSizeBytes,
    Instant createdAt,
    String appVersion,
    String schemaVersion,
    Map<String, Long> tableCounts,
    boolean compatible,
    String compatibilityNote,
    boolean encrypted,
    int attachmentCount) {}
