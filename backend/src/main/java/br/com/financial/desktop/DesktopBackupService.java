package br.com.financial.desktop;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.config.DesktopProperties;
import br.com.financial.desktop.dto.BackupInfoResponse;
import br.com.financial.desktop.dto.BackupManifest;
import br.com.financial.desktop.dto.StageRestoreResponse;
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
  private static final DateTimeFormatter FILE_TS_FORMAT =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

  private final DataSource dataSource;
  private final DesktopProperties desktopProperties;

  public BackupInfoResponse createBackup(String optionalDestinationPath) {
    Path target = resolveTargetBackupPath(optionalDestinationPath, "financial-backup");
    try (Connection conn = dataSource.getConnection()) {
      String schemaVersion = DesktopBackupArchive.readSchemaVersion(conn);
      BackupManifest manifest =
          DesktopBackupArchive.createBackupZip(
              conn, target, desktopProperties.getAppVersion(), schemaVersion);
      long size = Files.size(target);
      log.info("Created SQLite backup archive at {}", target.getFileName());
      return toResponse(target, size, manifest, schemaVersion);
    } catch (SQLException | IOException ex) {
      throw new IllegalStateException("Failed to create database backup: " + ex.getMessage(), ex);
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

  public BackupInfoResponse inspectBackup(String rawFilePath) {
    Path zipPath = requireExistingBackupFile(rawFilePath);
    String currentSchemaVersion = readCurrentSchemaVersion();
    return inspectAndValidateArchive(zipPath, currentSchemaVersion, null);
  }

  public StageRestoreResponse stageRestore(String rawFilePath) {
    Path zipPath = requireExistingBackupFile(rawFilePath);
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
      inspected = inspectAndValidateArchive(zipPath, currentSchemaVersion, stagedTemp);
      if (!inspected.compatible()) {
        throw new BadRequestException(inspected.compatibilityNote());
      }

      // Always capture a fresh safety backup before replacing the live database
      Path safetyPath =
          backupsDir.resolve("safety-pre-restore-" + FILE_TS_FORMAT.format(Instant.now()) + ".zip");
      try (Connection conn = dataSource.getConnection()) {
        DesktopBackupArchive.createBackupZip(
            conn, safetyPath, desktopProperties.getAppVersion(), currentSchemaVersion);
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
      if (manifestEntry == null || zip.getEntry(DesktopBackupArchive.DB_ENTRY_NAME) == null) {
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
      Path zipPath, String currentSchemaVersion, Path optionalExtractTarget) {
    Path tempDir = null;
    Path extractedDb = optionalExtractTarget;

    try (ZipFile zip = new ZipFile(zipPath.toFile())) {
      ZipEntry manifestEntry = zip.getEntry(DesktopBackupArchive.MANIFEST_ENTRY_NAME);
      ZipEntry dbEntry = zip.getEntry(DesktopBackupArchive.DB_ENTRY_NAME);
      if (manifestEntry == null || dbEntry == null) {
        throw new BadRequestException(
            "Invalid backup archive: missing manifest.json or financial.db");
      }

      BackupManifest manifest;
      try (InputStream in = zip.getInputStream(manifestEntry)) {
        manifest = DesktopBackupArchive.mapper().readValue(in, BackupManifest.class);
      }

      if (extractedDb == null) {
        tempDir = Files.createTempDirectory("financial-inspect-");
        extractedDb = tempDir.resolve(DesktopBackupArchive.DB_ENTRY_NAME);
      }

      try (InputStream dbIn = zip.getInputStream(dbEntry)) {
        Files.copy(dbIn, extractedDb, StandardCopyOption.REPLACE_EXISTING);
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
        note);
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

  private Path resolveBackupsDirectory() {
    if (StringUtils.hasText(desktopProperties.getBackupsDir())) {
      return Path.of(desktopProperties.getBackupsDir()).toAbsolutePath().normalize();
    }
    return Path.of(System.getProperty("user.home"), ".financial-system", "backups")
        .toAbsolutePath()
        .normalize();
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
