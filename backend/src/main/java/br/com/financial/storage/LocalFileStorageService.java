package br.com.financial.storage;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageService implements FileStorageService {

  private static final Map<String, String> EXTENSION_BY_MIME =
      Map.of(
          "application/pdf", ".pdf",
          "image/jpeg", ".jpg",
          "image/png", ".png",
          "image/webp", ".webp");

  private final Path rootDir;

  public LocalFileStorageService(StorageProperties storageProperties) {
    this.rootDir = Path.of(storageProperties.getLocalBaseDir()).toAbsolutePath().normalize();
    try {
      Files.createDirectories(this.rootDir);
    } catch (IOException ex) {
      throw new IllegalStateException(
          "Unable to initialize local file storage directory: " + this.rootDir, ex);
    }
  }

  @Override
  public StoredFile store(
      UUID companyId,
      StorageCategory category,
      String originalFileName,
      String contentType,
      byte[] content) {
    Objects.requireNonNull(companyId, "companyId is required");
    Objects.requireNonNull(category, "category is required");
    if (content == null || content.length == 0) {
      throw new BadRequestException("Cannot store empty file content");
    }

    String normalizedMime =
        contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
    String extension = EXTENSION_BY_MIME.getOrDefault(normalizedMime, "");
    String storageKey =
        companyId + "/" + category.getPath() + "/" + UUID.randomUUID() + extension;

    Path target = resolveSafePath(storageKey);
    Path parent = target.getParent();
    Path tempFile = null;
    try {
      if (parent != null) {
        Files.createDirectories(parent);
      }
      tempFile =
          Files.createTempFile(
              parent != null ? parent : rootDir, "upload-", ".tmp");
      Files.write(tempFile, content);
      Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
      String sha256 = sha256Hex(content);
      return new StoredFile(storageKey, originalFileName, normalizedMime, content.length, sha256);
    } catch (IOException ex) {
      if (tempFile != null) {
        try {
          Files.deleteIfExists(tempFile);
        } catch (IOException ignored) {
          // best-effort temp cleanup
        }
      }
      throw new IllegalStateException("Failed to store file on local storage", ex);
    }
  }

  @Override
  public Resource loadAsResource(String storageKey) {
    Path target = resolveSafePath(storageKey);
    if (!Files.isRegularFile(target)) {
      throw new ResourceNotFoundException("Stored file not found");
    }
    return new FileSystemResource(target);
  }

  @Override
  public byte[] loadAsBytes(String storageKey) {
    Path target = resolveSafePath(storageKey);
    if (!Files.isRegularFile(target)) {
      throw new ResourceNotFoundException("Stored file not found");
    }
    try {
      return Files.readAllBytes(target);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to read stored file", ex);
    }
  }

  @Override
  public boolean delete(String storageKey) {
    if (!StringUtils.hasText(storageKey)) {
      return false;
    }
    try {
      Path target = resolveSafePath(storageKey);
      return Files.deleteIfExists(target);
    } catch (BadRequestException ex) {
      log.warn("Rejected unsafe storage key deletion attempt: {}", storageKey);
      return false;
    } catch (IOException ex) {
      log.warn("Failed to delete stored file {}: {}", storageKey, ex.getMessage());
      return false;
    }
  }

  @Override
  public boolean exists(String storageKey) {
    if (!StringUtils.hasText(storageKey)) {
      return false;
    }
    try {
      return Files.isRegularFile(resolveSafePath(storageKey));
    } catch (BadRequestException ex) {
      return false;
    }
  }

  @Override
  public List<StoredObjectInfo> listObjectsOlderThan(Instant cutoff) {
    if (!Files.isDirectory(rootDir)) {
      return List.of();
    }
    List<StoredObjectInfo> objects = new ArrayList<>();
    try (Stream<Path> stream = Files.walk(rootDir)) {
      stream
          .filter(Files::isRegularFile)
          .filter(path -> !path.getFileName().toString().endsWith(".tmp"))
          .forEach(
              path -> {
                try {
                  Instant lastModified = Files.getLastModifiedTime(path).toInstant();
                  if (lastModified.isBefore(cutoff)) {
                    String relativeKey =
                        rootDir.relativize(path.toAbsolutePath().normalize())
                            .toString()
                            .replace('\\', '/');
                    objects.add(new StoredObjectInfo(relativeKey, lastModified));
                  }
                } catch (IOException ex) {
                  log.warn("Unable to inspect stored object {}: {}", path, ex.getMessage());
                }
              });
    } catch (IOException ex) {
      log.warn("Failed to scan local storage directory {}: {}", rootDir, ex.getMessage());
    }
    return objects;
  }

  Path resolveSafePath(String storageKey) {
    if (!StringUtils.hasText(storageKey)
        || storageKey.indexOf('\0') >= 0
        || storageKey.startsWith("/")
        || storageKey.startsWith("\\")) {
      throw new BadRequestException("Invalid storage key");
    }
    String normalizedInput = storageKey.replace('\\', '/');
    for (String segment : normalizedInput.split("/")) {
      if ("..".equals(segment) || ".".equals(segment) || segment.isEmpty()) {
        throw new BadRequestException("Invalid storage key path segment");
      }
    }
    Path resolved = rootDir.resolve(normalizedInput).normalize();
    if (!resolved.startsWith(rootDir) || resolved.equals(rootDir)) {
      throw new BadRequestException("Storage key escapes root directory");
    }
    return resolved;
  }

  private static String sha256Hex(byte[] content) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(content));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
    }
  }
}
