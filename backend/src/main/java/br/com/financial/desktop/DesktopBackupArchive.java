package br.com.financial.desktop;

import br.com.financial.desktop.dto.BackupManifest;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared SQLite-safe backup archive builder and integrity verifier used by both migration
 * preflight checks and user-initiated backup/restore flows.
 */
public final class DesktopBackupArchive {

  public static final String PRODUCT_NAME = "Financial System";
  public static final String DB_ENTRY_NAME = "financial.db";
  public static final String ENCRYPTED_DB_ENTRY_NAME = "financial.db.enc";
  public static final String MANIFEST_ENTRY_NAME = "manifest.json";
  public static final String FILES_PREFIX = "files/";
  public static final int FORMAT_VERSION = 2;

  private static final List<String> TRACKED_TABLES =
      List.of(
          "companies",
          "customers",
          "products",
          "reservations",
          "reservation_items",
          "reservation_installments",
          "reservation_payments",
          "payment_allocations",
          "installment_balance_adjustments",
          "reservation_status_history",
          "company_pdf_settings",
          "company_pdf_assets");

  private static final ObjectMapper MAPPER = JsonMapper.builder().build();

  private DesktopBackupArchive() {}

  public static void verifyIntegrity(Connection conn) throws SQLException {
    try (Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("PRAGMA integrity_check")) {
      if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
        String detail = rs.getRow() > 0 ? rs.getString(1) : "empty result";
        throw new IllegalStateException(
            "Local SQLite database integrity check failed ("
                + detail
                + "). Restore from a known-good backup before continuing.");
      }
    }
  }

  public static String readSchemaVersion(JdbcTemplate jdbcTemplate) {
    try {
      String version =
          jdbcTemplate.queryForObject(
              "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 1",
              String.class);
      return version != null ? version : "0";
    } catch (Exception ignored) {
      return "0";
    }
  }

  public static String readSchemaVersion(Connection conn) {
    try (Statement stmt = conn.createStatement();
        ResultSet rs =
            stmt.executeQuery(
                "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 1")) {
      if (rs.next()) {
        String version = rs.getString(1);
        return version != null ? version : "0";
      }
    } catch (SQLException ignored) {
      // flyway_schema_history may not exist yet on an empty DB
    }
    return "0";
  }

  public static BackupManifest createBackupZip(
      Connection conn, Path targetZipPath, String appVersion, String schemaVersion)
      throws SQLException, IOException {
    return createBackupZip(conn, targetZipPath, appVersion, schemaVersion, null, null);
  }

  public static BackupManifest createBackupZip(
      Connection conn,
      Path targetZipPath,
      String appVersion,
      String schemaVersion,
      Path storageDir,
      char[] encryptionPassword)
      throws SQLException, IOException {
    Path parent = targetZipPath.toAbsolutePath().normalize().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }

    boolean encrypted = encryptionPassword != null && encryptionPassword.length > 0;
    Path tempDir = Files.createTempDirectory("financial-backup-");
    Path snapshotDb = tempDir.resolve(DB_ENTRY_NAME);
    Path tempZip =
        (parent != null ? parent : tempDir).resolve("." + targetZipPath.getFileName() + ".tmp");

    try {
      boolean previousAutoCommit = conn.getAutoCommit();
      if (!previousAutoCommit) {
        conn.setAutoCommit(true);
      }
      try (Statement stmt = conn.createStatement()) {
        String sqlPath = snapshotDb.toAbsolutePath().toString().replace("\\", "/").replace("'", "''");
        stmt.execute("VACUUM INTO '" + sqlPath + "'");
      } finally {
        if (!previousAutoCommit) {
          conn.setAutoCommit(false);
        }
      }

      String sha256 = sha256Hex(snapshotDb);
      Map<String, Long> tableCounts = readTableCounts(conn);
      int attachmentCount = 0;

      List<Path> storageFiles = List.of();
      Path normalizedStorageDir = null;
      if (storageDir != null && Files.isDirectory(storageDir)) {
        normalizedStorageDir = storageDir.toAbsolutePath().normalize();
        try (Stream<Path> walk = Files.walk(normalizedStorageDir)) {
          storageFiles =
              walk.filter(p -> Files.isRegularFile(p) && !Files.isSymbolicLink(p)).toList();
        }
        attachmentCount = storageFiles.size();
      }

      BackupManifest manifest =
          new BackupManifest(
              PRODUCT_NAME,
              appVersion,
              schemaVersion,
              Instant.now(),
              sha256,
              tableCounts,
              FORMAT_VERSION,
              encrypted,
              attachmentCount);

      byte[] manifestBytes = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest);

      try (OutputStream out = Files.newOutputStream(tempZip);
          ZipOutputStream zos = new ZipOutputStream(out)) {
        zos.putNextEntry(new ZipEntry(MANIFEST_ENTRY_NAME));
        zos.write(manifestBytes);
        zos.closeEntry();

        if (encrypted) {
          byte[] encryptedDb =
              BackupCrypto.encrypt(Files.readAllBytes(snapshotDb), encryptionPassword);
          zos.putNextEntry(new ZipEntry(ENCRYPTED_DB_ENTRY_NAME));
          zos.write(encryptedDb);
          zos.closeEntry();
        } else {
          zos.putNextEntry(new ZipEntry(DB_ENTRY_NAME));
          Files.copy(snapshotDb, zos);
          zos.closeEntry();
        }

        if (normalizedStorageDir != null) {
          for (Path file : storageFiles) {
            String rel = normalizedStorageDir.relativize(file).toString().replace("\\", "/");
            if (rel.isEmpty() || rel.contains("..") || rel.startsWith("/")) {
              continue;
            }
            zos.putNextEntry(new ZipEntry(FILES_PREFIX + rel));
            Files.copy(file, zos);
            zos.closeEntry();
          }
        }
      }

      Files.move(tempZip, targetZipPath, StandardCopyOption.REPLACE_EXISTING);
      return manifest;
    } finally {
      Files.deleteIfExists(tempZip);
      Files.deleteIfExists(snapshotDb);
      Files.deleteIfExists(tempDir);
    }
  }

  public static int extractStorageFilesSafely(ZipFile zip, Path targetStorageDir)
      throws IOException {
    if (targetStorageDir == null) {
      return 0;
    }
    Path normalizedRoot = targetStorageDir.toAbsolutePath().normalize();
    int extracted = 0;
    Enumeration<? extends ZipEntry> entries = zip.entries();
    while (entries.hasMoreElements()) {
      ZipEntry entry = entries.nextElement();
      if (entry.isDirectory()) {
        continue;
      }
      String name = entry.getName().replace("\\", "/");
      if (!name.startsWith(FILES_PREFIX)) {
        continue;
      }
      String relative = name.substring(FILES_PREFIX.length());
      if (relative.isEmpty()
          || relative.startsWith("/")
          || relative.contains("..")
          || relative.contains(":")) {
        throw new IllegalArgumentException("Unsafe archive entry path rejected: " + name);
      }
      Path destination = normalizedRoot.resolve(relative).normalize();
      if (!destination.startsWith(normalizedRoot)) {
        throw new IllegalArgumentException("Archive entry escapes storage directory: " + name);
      }
      Path parent = destination.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      try (InputStream in = zip.getInputStream(entry)) {
        Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
      }
      extracted++;
    }
    return extracted;
  }

  public static Map<String, Long> readTableCounts(Connection conn) {
    Map<String, Long> counts = new LinkedHashMap<>();
    for (String table : TRACKED_TABLES) {
      if (!tableExists(conn, table)) {
        counts.put(table, 0L);
        continue;
      }
      try (Statement stmt = conn.createStatement();
          ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
        counts.put(table, rs.next() ? rs.getLong(1) : 0L);
      } catch (SQLException ignored) {
        counts.put(table, 0L);
      }
    }
    return counts;
  }

  private static boolean tableExists(Connection conn, String tableName) {
    try (PreparedStatement ps =
        conn.prepareStatement(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?")) {
      ps.setString(1, tableName);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next();
      }
    } catch (SQLException ignored) {
      return false;
    }
  }

  public static String sha256Hex(Path file) throws IOException {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[8192];
      try (InputStream in = Files.newInputStream(file)) {
        int read;
        while ((read = in.read(buffer)) != -1) {
          digest.update(buffer, 0, read);
        }
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
    }
  }

  public static ObjectMapper mapper() {
    return MAPPER;
  }
}
