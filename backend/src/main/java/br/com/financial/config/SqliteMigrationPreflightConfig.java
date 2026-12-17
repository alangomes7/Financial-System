package br.com.financial.config;

import br.com.financial.desktop.DesktopBackupArchive;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.util.StringUtils;

/**
 * Runs SQLite integrity preflight checks before Flyway migrations and creates an automatic safety
 * backup whenever an existing desktop installation upgrades to a newer schema version.
 */
@Slf4j
@Profile("desktop")
@Configuration
public class SqliteMigrationPreflightConfig {

  private static final DateTimeFormatter TS_FORMAT =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

  @Bean
  public FlywayMigrationStrategy sqliteFlywayMigrationStrategy(DesktopProperties desktopProperties) {
    return flyway -> {
      DataSource ds = flyway.getConfiguration().getDataSource();
      try (Connection conn = ds.getConnection()) {
        DesktopBackupArchive.verifyIntegrity(conn);
      } catch (IllegalStateException ex) {
        throw ex;
      } catch (Exception ex) {
        throw new IllegalStateException(
            "Unable to run SQLite preflight integrity check: " + ex.getMessage(), ex);
      }

      MigrationInfoService info = flyway.info();
      MigrationInfo current = info.current();
      MigrationInfo[] pending = info.pending();

      Path safetyBackupPath = null;
      if (current != null && pending != null && pending.length > 0) {
        String currentVersion = current.getVersion().getVersion();
        Path backupsDir = resolveBackupsDir(desktopProperties);
        safetyBackupPath =
            backupsDir.resolve(
                "safety-pre-migration-v"
                    + currentVersion
                    + "-"
                    + TS_FORMAT.format(Instant.now())
                    + ".zip");
        try (Connection conn = ds.getConnection()) {
          DesktopBackupArchive.createBackupZip(
              conn, safetyBackupPath, desktopProperties.getAppVersion(), currentVersion);
          log.info(
              "Created pre-migration safety backup {} before applying {} pending migration(s)",
              safetyBackupPath.getFileName(),
              pending.length);
        } catch (Exception ex) {
          throw new IllegalStateException(
              "Failed to create pre-migration safety backup before upgrading schema: "
                  + ex.getMessage(),
              ex);
        }
      }

      try {
        flyway.migrate();
      } catch (RuntimeException ex) {
        if (safetyBackupPath != null) {
          log.error(
              "Database migration failed; pre-migration safety backup is preserved at {}",
              safetyBackupPath);
        }
        throw ex;
      }
    };
  }

  private static Path resolveBackupsDir(DesktopProperties props) {
    if (StringUtils.hasText(props.getBackupsDir())) {
      return Path.of(props.getBackupsDir()).toAbsolutePath().normalize();
    }
    return Path.of(System.getProperty("user.home"), ".financial-system", "backups")
        .toAbsolutePath()
        .normalize();
  }
}
