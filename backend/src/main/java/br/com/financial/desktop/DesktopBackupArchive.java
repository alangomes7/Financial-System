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
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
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
  public static final String MANIFEST_ENTRY_NAME = "manifest.json";

  private static final List<String> TRACKED_TABLES =
      List.of("companies", "customers", "products", "sales", "installments", "payments");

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
    Path parent = targetZipPath.toAbsolutePath().normalize().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }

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
      BackupManifest manifest =
          new BackupManifest(
              PRODUCT_NAME,
              appVersion,
              schemaVersion,
              Instant.now(),
              sha256,
              tableCounts);

      byte[] manifestBytes = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest);

      try (OutputStream out = Files.newOutputStream(tempZip);
          ZipOutputStream zos = new ZipOutputStream(out)) {
        zos.putNextEntry(new ZipEntry(MANIFEST_ENTRY_NAME));
        zos.write(manifestBytes);
        zos.closeEntry();

        zos.putNextEntry(new ZipEntry(DB_ENTRY_NAME));
        Files.copy(snapshotDb, zos);
        zos.closeEntry();
      }

      Files.move(tempZip, targetZipPath, StandardCopyOption.REPLACE_EXISTING);
      return manifest;
    } finally {
      Files.deleteIfExists(tempZip);
      Files.deleteIfExists(snapshotDb);
      Files.deleteIfExists(tempDir);
    }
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
