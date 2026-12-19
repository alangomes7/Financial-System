package br.com.financial.desktop.dto;

public record CreateBackupRequest(String destinationPath, String encryptionPassword) {

  public CreateBackupRequest(String destinationPath) {
    this(destinationPath, null);
  }
}
