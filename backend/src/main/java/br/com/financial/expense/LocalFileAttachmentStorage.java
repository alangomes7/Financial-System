package br.com.financial.expense;

import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class LocalFileAttachmentStorage implements AttachmentStorage {

  private final Path rootDirectory;

  public LocalFileAttachmentStorage(AttachmentProperties properties) {
    this.rootDirectory = Paths.get(properties.getStorageDir()).toAbsolutePath().normalize();
  }

  @Override
  public void store(UUID companyId, String storageKey, byte[] content) {
    Path target = resolveSafePath(companyId, storageKey);
    try {
      Files.createDirectories(target.getParent());
      Files.write(target, content);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to store attachment file", ex);
    }
  }

  @Override
  public byte[] load(UUID companyId, String storageKey) {
    Path target = resolveSafePath(companyId, storageKey);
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
  public void delete(UUID companyId, String storageKey) {
    Path target = resolveSafePath(companyId, storageKey);
    try {
      Files.deleteIfExists(target);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to delete attachment file", ex);
    }
  }

  private Path resolveSafePath(UUID companyId, String storageKey) {
    if (companyId == null) {
      throw new InvalidRequestException("Company ID is required for attachment storage");
    }
    if (storageKey == null
        || storageKey.isBlank()
        || storageKey.contains("..")
        || storageKey.contains("/")
        || storageKey.contains("\\")) {
      throw new InvalidRequestException("Invalid attachment storage key");
    }
    Path companyRoot = rootDirectory.resolve(companyId.toString()).normalize();
    if (!companyRoot.startsWith(rootDirectory)) {
      throw new InvalidRequestException("Company attachment path escapes storage root");
    }
    Path resolved = companyRoot.resolve(storageKey).normalize();
    if (!resolved.startsWith(companyRoot)) {
      throw new InvalidRequestException("Attachment path escapes company storage root");
    }
    return resolved;
  }
}
