package br.com.financial.desktop.dto;

import jakarta.validation.constraints.NotBlank;

public record InspectBackupRequest(
    @NotBlank(message = "Backup file path is required") String filePath,
    String encryptionPassword) {

  public InspectBackupRequest(String filePath) {
    this(filePath, null);
  }
}
