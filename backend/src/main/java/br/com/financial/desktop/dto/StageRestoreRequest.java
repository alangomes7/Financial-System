package br.com.financial.desktop.dto;

import jakarta.validation.constraints.NotBlank;

public record StageRestoreRequest(
    @NotBlank(message = "Backup file path is required") String filePath,
    String password,
    String encryptionPassword) {}
