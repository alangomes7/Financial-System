package br.com.financial.desktop;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.config.DesktopProperties;
import br.com.financial.desktop.dto.BackupInfoResponse;
import br.com.financial.desktop.dto.BackupManifest;
import br.com.financial.desktop.dto.StageRestoreRequest;
import br.com.financial.desktop.dto.StageRestoreResponse;
import br.com.financial.security.PasswordConfirmationService;
import br.com.financial.storage.StorageProperties;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Profile("desktop")
@Service
@RequiredArgsConstructor
public class DesktopBackupService {

  public static final String STAGED_RESTORE_FILE = ".staged-restore.db";
  public static final String DEFAULT_BACKUP_PREFIX = "financial-system-backup";
  private static final DateTimeFormatter FILE_TS_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss").withZone(ZoneOffset.UTC);

  private final DataSource dataSource;
  private final DesktopProperties desktopProperties;
  private final StorageProperties storageProperties;
  private final PasswordConfirmationService passwordConfirmationService;

  public BackupInfoResponse createBackup(String optionalDestinationPath) {
    return createBackup(optionalDestinationPath, null, DEFAULT_BACKUP_PREFIX);
  }

  public BackupInfoResponse createBackup(
      String optionalDestinationPath, String encryptionPassword) {
    return createBackup(optionalDestinationPath, encryptionPassword, DEFAULT_BACKUP_PREFIX);
  }

  public BackupInfoResponse createBackup(
      String optionalDestinationPath, String encryptionPassword, String prefix) {
    Path target = resolveTargetBackupPath(optionalDestinationPath, prefix);
    Path storageDir = resolveStorageDirectory();
    char[] encChars = StringUtils.hasText(encryptionPassword) ? encryptionPassword.toCharArray() : null;
    try (Connection conn = dataSource.getConnection()) {
      String schemaVersion = DesktopBackupArchive.readSchemaVersion(conn);
      BackupManifest manifest =
          DesktopBackupArchive.createBackupZip(
              conn, target, desktopProperties.getAppVersion(), schemaVersion, storageDir, encChars);
      long size = Files.size(target);
      log.info("Created SQLite backup archive at {} (encrypted={})", target.getFileName(), manifest.encrypted());
      return toResponse(target, size, manifest, schemaVersion);
    } catch (SQLException | IOException ex) {
      throw new IllegalStateException("Failed to create database backup: " + ex.getMessage(), ex);
    } finally {
      if (encChars != null) {
        java.util.Arrays.fill(encChars, '\0');
      }
    }
  }

  public List<BackupInfoResponse> listBackups() {
    Path backupsDir = resolveBackupsDirectory();
    if (!Files.isDirectory(backupsDir)) {
      return List.of();
    }

    String currentSchemaVersion = readCurrentSchemaVersion();
    List<BackupInfoResponse> items = new ArrayList<>();
    try (Stream<Path> stream = Files.list(backupsDir)) {
      stream
          .filter(Files::isRegularFile)
          .filter(
              p -> {
                String name = p.getFileName().toString();
                return name.endsWith(".zip") && !name.startsWith(".");
              })
          .forEach(
              zipPath -> {
                try {
                  items.add(readBackupSummary(zipPath, currentSchemaVersion));
                } catch (Exception ex) {
                  log.warn("Skipping unreadable backup archive {}: {}", zipPath.getFileName(), ex.getMessage());
                }
              });
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to list backup archives", ex);
    }

    items.sort(
        Comparator.comparing(
                BackupInfoResponse::createdAt, Comparator.nullsLast(Comparator.naturalOrder()))
            .reversed());
    return items;
  }

  public Path loadBackupForDownload(String fileName) {
    if (!StringUtils.hasText(fileName)
        || fileName.contains("..")
        || fileName.contains("/")
        || fileName.contains("\\")
        || !fileName.toLowerCase().endsWith(".zip")) {
      throw new BadRequestException("Invalid backup file name");
    }
    Path backupsDir = resolveBackupsDirectory();
    Path file = backupsDir.resolve(fileName.trim()).normalize();
    if (!file.startsWith(backupsDir) || !Files.isRegularFile(file)) {
      throw new ResourceNotFoundException("Backup file not found: " + fileName);
    }
    return file;
  }

  public BackupInfoResponse inspectBackup(String rawFilePath) {
    return inspectBackup(rawFilePath, null);
  }

  public BackupInfoResponse inspectBackup(String rawFilePath, String encryptionPassword) {
    Path zipPath = requireExistingBackupFile(rawFilePath);
    String currentSchemaVersion = readCurrentSchemaVersion();
    return inspectAndValidateArchive(zipPath, currentSchemaVersion, null, encryptionPassword, false);
  }

  public StageRestoreResponse stageRestore(String rawFilePath) {
    return stageRestore(new StageRestoreRequest(rawFilePath, null, null));
  }

  public StageRestoreResponse stageRestore(StageRestoreRequest request) {
    passwordConfirmationService.verifyCurrentUserPassword(request.password());

    Path zipPath = requireExistingBackupFile(request.filePath());
    String currentSchemaVersion = readCurrentSchemaVersion();

    Path backupsDir = resolveBackupsDirectory();
    try {
      Files.createDirectories(backupsDir);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to access backups directory", ex);
    }

    Path stagedDb = backupsDir.resolve(STAGED_RESTORE_FILE);
    Path stagedTemp = backupsDir.resolve(".staged-restore.tmp");

    BackupInfoResponse inspected;
    try {
      inspected =
          inspectAndValidateArchive(
              zipPath, currentSchemaVersion, stagedTemp, request.encryptionPassword(), true);
      if (!inspected.compatible()) {
        throw new BadRequestException(inspected.compatibilityNote());
      }

      // Always capture a fresh safety backup before replacing the live database
      Path safetyPath =
          backupsDir.resolve("safety-pre-restore-" + FILE_TS_FORMAT.format(Instant.now()) + ".zip");
      try (Connection conn = dataSource.getConnection()) {
        DesktopBackupArchive.createBackupZip(
            conn,
            safetyPath,
            desktopProperties.getAppVersion(),
            currentSchemaVersion,
            resolveStorageDirectory(),
            null);
      }

      Files.move(stagedTemp, stagedDb, StandardCopyOption.REPLACE_EXISTING);
      log.info(
          "Staged verified restore from {} with safety backup {}",
          zipPath.getFileName(),
          safetyPath.getFileName());
      return new StageRestoreResponse(
          safetyPath.toAbsolutePath().toString(), STAGED_RESTORE_FILE, inspected);
    } catch (SQLException | IOException ex) {
      throw new IllegalStateException("Failed to stage database restore: " + ex.getMessage(), ex);
    } finally {
      try {
        Files.deleteIfExists(stagedTemp);
      } catch (IOException ignored) {
        // ignore cleanup errors
      }
    }
  }

  private BackupInfoResponse readBackupSummary(Path zipPath, String currentSchemaVersion)
      throws IOException {
    try (ZipFile zip = new ZipFile(zipPath.toFile())) {
      ZipEntry manifestEntry = zip.getEntry(DesktopBackupArchive.MANIFEST_ENTRY_NAME);
      boolean hasDb =
          zip.getEntry(DesktopBackupArchive.DB_ENTRY_NAME) != null
              || zip.getEntry(DesktopBackupArchive.ENCRYPTED_DB_ENTRY_NAME) != null;
      if (manifestEntry == null || !hasDb) {
        throw new BadRequestException("Backup archive is missing required metadata or database");
      }
      BackupManifest manifest;
      try (InputStream in = zip.getInputStream(manifestEntry)) {
        manifest = DesktopBackupArchive.mapper().readValue(in, BackupManifest.class);
      }
      return toResponse(zipPath, Files.size(zipPath), manifest, currentSchemaVersion);
    }
  }

  private BackupInfoResponse inspectAndValidateArchive(
      Path zipPath,
      String currentSchemaVersion,
      Path optionalExtractTarget,
      String encryptionPassword,
      boolean restoreFiles) {
    Path tempDir = null;
    Path extractedDb = optionalExtractTarget;

    try (ZipFile zip = new ZipFile(zipPath.toFile())) {
      ZipEntry manifestEntry = zip.getEntry(DesktopBackupArchive.MANIFEST_ENTRY_NAME);
      if (manifestEntry == null) {
        throw new BadRequestException("Invalid backup archive: missing manifest.json");
      }

      BackupManifest manifest;
      try (InputStream in = zip.getInputStream(manifestEntry)) {
        manifest = DesktopBackupArchive.mapper().readValue(in, BackupManifest.class);
      }

      ZipEntry dbEntry =
          manifest.encrypted()
              ? zip.getEntry(DesktopBackupArchive.ENCRYPTED_DB_ENTRY_NAME)
              : zip.getEntry(DesktopBackupArchive.DB_ENTRY_NAME);
      if (dbEntry == null) {
        throw new BadRequestException(
            manifest.encrypted()
                ? "Invalid backup archive: missing encrypted database payload"
                : "Invalid backup archive: missing financial.db");
      }

      if (extractedDb == null) {
        tempDir = Files.createTempDirectory("financial-inspect-");
        extractedDb = tempDir.resolve(DesktopBackupArchive.DB_ENTRY_NAME);
      }

      if (manifest.encrypted()) {
        if (!StringUtils.hasText(encryptionPassword)) {
          throw new BadRequestException(
              "Backup encryption password is required to inspect or restore this archive.");
        }
        byte[] encryptedBytes;
        try (InputStream dbIn = zip.getInputStream(dbEntry)) {
          encryptedBytes = dbIn.readAllBytes();
        }
        char[] chars = encryptionPassword.toCharArray();
        try {
          byte[] plaintext = BackupCrypto.decrypt(encryptedBytes, chars);
          Files.write(extractedDb, plaintext);
        } finally {
          java.util.Arrays.fill(chars, '\0');
        }
      } else {
        try (InputStream dbIn = zip.getInputStream(dbEntry)) {
          Files.copy(dbIn, extractedDb, StandardCopyOption.REPLACE_EXISTING);
        }
      }

      String actualSha = DesktopBackupArchive.sha256Hex(extractedDb);
      if (!StringUtils.hasText(manifest.sha256())
          || !manifest.sha256().equalsIgnoreCase(actualSha)) {
        throw new BadRequestException(
            "Backup checksum verification failed. The archive may be corrupted or modified.");
      }

      try (Connection checkConn =
          DriverManager.getConnection("jdbc:sqlite:" + extractedDb.toAbsolutePath())) {
        DesktopBackupArchive.verifyIntegrity(checkConn);
        String actualSchema = DesktopBackupArchive.readSchemaVersion(checkConn);
        if ("0".equals(actualSchema)) {
          throw new BadRequestException("Backup database does not contain valid Flyway metadata.");
        }
      }

      if (restoreFiles) {
        Path storageDir = resolveStorageDirectory();
        if (storageDir != null) {
          DesktopBackupArchive.extractStorageFilesSafely(zip, storageDir);
        }
      }

      return toResponse(zipPath, Files.size(zipPath), manifest, currentSchemaVersion);
    } catch (BadRequestException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new BadRequestException("Unable to verify backup archive: " + ex.getMessage());
    } finally {
      if (tempDir != null) {
        try {
          Files.deleteIfExists(tempDir.resolve(DesktopBackupArchive.DB_ENTRY_NAME));
          Files.deleteIfExists(tempDir);
        } catch (IOException ignored) {
          // ignore
        }
      }
    }
  }

  private BackupInfoResponse toResponse(
      Path zipPath, long fileSizeBytes, BackupManifest manifest, String currentSchemaVersion) {
    int backupSchema = parseSchemaVersion(manifest.schemaVersion());
    int currentSchema = parseSchemaVersion(currentSchemaVersion);
    boolean compatible = backupSchema > 0 && backupSchema <= currentSchema;
    String note =
        compatible
            ? (backupSchema < currentSchema
                ? "Older schema version (v"
                    + backupSchema
                    + "); pending migrations up to v"
                    + currentSchema
                    + " will run automatically."
                : "Matches current database schema (v" + currentSchema + ").")
            : "Backup schema (v"
                + manifest.schemaVersion()
                + ") is newer than this application version (v"
                + currentSchemaVersion
                + "). Please update Financial System first.";

    Map<String, Long> counts = manifest.tableCounts() != null ? manifest.tableCounts() : Map.of();

    return new BackupInfoResponse(
        zipPath.getFileName().toString(),
        zipPath.toAbsolutePath().toString(),
        fileSizeBytes,
        manifest.createdAt(),
        manifest.appVersion(),
        manifest.schemaVersion(),
        counts,
        compatible,
        note,
        manifest.encrypted(),
        manifest.attachmentCount());
  }

  private static int parseSchemaVersion(String version) {
    if (!StringUtils.hasText(version)) {
      return 0;
    }
    try {
      return Integer.parseInt(version.trim());
    } catch (NumberFormatException ignored) {
      return 0;
    }
  }

  private String readCurrentSchemaVersion() {
    try (Connection conn = dataSource.getConnection()) {
      return DesktopBackupArchive.readSchemaVersion(conn);
    } catch (SQLException ignored) {
      return "0";
    }
  }

  public Path resolveBackupsDirectory() {
    if (StringUtils.hasText(desktopProperties.getBackupsDir())) {
      return Path.of(desktopProperties.getBackupsDir()).toAbsolutePath().normalize();
    }
    return Path.of(System.getProperty("user.home"), ".financial-system", "backups")
        .toAbsolutePath()
        .normalize();
  }

  private Path resolveStorageDirectory() {
    if (storageProperties != null && StringUtils.hasText(storageProperties.getLocalBaseDir())) {
      return Path.of(storageProperties.getLocalBaseDir()).toAbsolutePath().normalize();
    }
    return null;
  }

  private Path resolveTargetBackupPath(String optionalDestinationPath, String prefix) {
    if (StringUtils.hasText(optionalDestinationPath)) {
      String trimmed = optionalDestinationPath.trim();
      if (!trimmed.toLowerCase().endsWith(".zip")) {
        trimmed = trimmed + ".zip";
      }
      return Path.of(trimmed).toAbsolutePath().normalize();
    }
    Path backupsDir = resolveBackupsDirectory();
    String fileName = prefix + "-" + FILE_TS_FORMAT.format(Instant.now()) + ".zip";
    return backupsDir.resolve(fileName);
  }

  private static Path requireExistingBackupFile(String rawFilePath) {
    if (!StringUtils.hasText(rawFilePath)) {
      throw new BadRequestException("Backup file path is required");
    }
    Path zipPath = Path.of(rawFilePath.trim()).toAbsolutePath().normalize();
    if (!Files.isRegularFile(zipPath)) {
      throw new ResourceNotFoundException("Backup file not found: " + zipPath.getFileName());
    }
    return zipPath;
  }
}
