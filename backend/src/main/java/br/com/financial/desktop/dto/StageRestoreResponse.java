package br.com.financial.desktop.dto;

public record StageRestoreResponse(
    String safetyBackupPath, String stagedFileName, BackupInfoResponse backup) {}
