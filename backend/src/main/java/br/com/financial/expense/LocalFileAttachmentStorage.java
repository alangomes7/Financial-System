package br.com.financial.expense;

import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.stereotype.Component;

@Component
public class LocalFileAttachmentStorage implements AttachmentStorage {

  private final Path rootDirectory;

  public LocalFileAttachmentStorage(AttachmentProperties properties) {
    this.rootDirectory = Paths.get(properties.getStorageDir()).toAbsolutePath().normalize();
  }

  @Override
  public void store(String storageKey, byte[] content) {
    Path target = resolveSafePath(storageKey);
    try {
      Files.createDirectories(rootDirectory);
      Files.write(target, content);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to store attachment file", ex);
    }
  }

  @Override
  public byte[] load(String storageKey) {
    Path target = resolveSafePath(storageKey);
    if (!Files.exists(target)) {
      throw new ResourceNotFoundException("Attachment file content not found");
    }
    try {
      return Files.readAllBytes(target);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to read attachment file", ex);
    }
  }

  @Override
  public void delete(String storageKey) {
    Path target = resolveSafePath(storageKey);
    try {
      Files.deleteIfExists(target);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to delete attachment file", ex);
    }
  }

  private Path resolveSafePath(String storageKey) {
    if (storageKey == null
        || storageKey.isBlank()
        || storageKey.contains("..")
        || storageKey.contains("/")
        || storageKey.contains("\\")) {
      throw new InvalidRequestException("Invalid attachment storage key");
    }
    Path resolved = rootDirectory.resolve(storageKey).normalize();
    if (!resolved.startsWith(rootDirectory)) {
      throw new InvalidRequestException("Attachment path escapes storage root");
    }
    return resolved;
  }
}
