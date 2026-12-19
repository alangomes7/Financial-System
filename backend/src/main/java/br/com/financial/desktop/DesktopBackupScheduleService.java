package br.com.financial.desktop;

import br.com.financial.desktop.dto.BackupScheduleConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Profile("desktop")
@Service
@RequiredArgsConstructor
public class DesktopBackupScheduleService {

  private static final String CONFIG_FILE = "backup-schedule.json";
  private static final String AUTO_PREFIX = "financial-system-auto";
  private static final DateTimeFormatter FILE_TS_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss").withZone(ZoneOffset.UTC);

  private final DesktopBackupService desktopBackupService;

  public synchronized BackupScheduleConfig getConfig() {
    Path file = configFilePath();
    if (!Files.isRegularFile(file)) {
      return BackupScheduleConfig.defaults();
    }
    try {
      return DesktopBackupArchive.mapper().readValue(file.toFile(), BackupScheduleConfig.class);
    } catch (Exception ex) {
      log.warn("Failed to read backup schedule config, using defaults: {}", ex.getMessage());
      return BackupScheduleConfig.defaults();
    }
  }

  public synchronized BackupScheduleConfig saveConfig(BackupScheduleConfig input) {
    BackupScheduleConfig existing = getConfig();
    String frequency = normalizeFrequency(input != null ? input.frequency() : null);
    int retention =
        input != null && input.retentionCount() >= 1
            ? Math.min(input.retentionCount(), 365)
            : 7;
    String destinationDir =
        input != null && StringUtils.hasText(input.destinationDir())
            ? input.destinationDir().trim()
            : null;
    BackupScheduleConfig updated =
        new BackupScheduleConfig(
            input != null && input.enabled(),
            frequency,
            destinationDir,
            retention,
            existing.lastAutoBackupAt(),
            existing.lastStatus(),
            existing.lastError());
    writeConfig(updated);
    return updated;
  }

  @Scheduled(fixedDelay = 3_600_000L, initialDelay = 60_000L)
  public synchronized void runScheduledBackupIfDue() {
    BackupScheduleConfig config = getConfig();
    if (!config.enabled()) {
      return;
    }
    Duration interval = intervalFor(config.frequency());
    Instant now = Instant.now();
    if (config.lastAutoBackupAt() != null
        && Duration.between(config.lastAutoBackupAt(), now).compareTo(interval) < 0) {
      return;
    }

    Path dir =
        StringUtils.hasText(config.destinationDir())
            ? Path.of(config.destinationDir()).toAbsolutePath().normalize()
            : desktopBackupService.resolveBackupsDirectory();
    try {
      Files.createDirectories(dir);
      Path target = dir.resolve(AUTO_PREFIX + "-" + FILE_TS_FORMAT.format(now) + ".zip");
      desktopBackupService.createBackup(target.toString(), null, AUTO_PREFIX);
      pruneOldAutoBackups(dir, config.retentionCount());
      writeConfig(
          new BackupScheduleConfig(
              config.enabled(),
              config.frequency(),
              config.destinationDir(),
              config.retentionCount(),
              now,
              "SUCCESS",
              null));
      log.info("Automatic backup completed: {}", target.getFileName());
    } catch (Exception ex) {
      log.error("Automatic backup failed: {}", ex.getMessage(), ex);
      writeConfig(
          new BackupScheduleConfig(
              config.enabled(),
              config.frequency(),
              config.destinationDir(),
              config.retentionCount(),
              config.lastAutoBackupAt(),
              "FAILED",
              ex.getMessage()));
    }
  }

  private void pruneOldAutoBackups(Path dir, int retentionCount) {
    if (retentionCount < 1 || !Files.isDirectory(dir)) {
      return;
    }
    try (Stream<Path> stream = Files.list(dir)) {
      List<Path> autoBackups =
          stream
              .filter(Files::isRegularFile)
              .filter(
                  p -> {
                    String name = p.getFileName().toString();
                    return name.startsWith(AUTO_PREFIX + "-") && name.endsWith(".zip");
                  })
              .sorted(Comparator.comparing(this::lastModifiedTimeSafe).reversed())
              .toList();
      for (int i = retentionCount; i < autoBackups.size(); i++) {
        Files.deleteIfExists(autoBackups.get(i));
      }
    } catch (IOException ex) {
      log.warn("Failed to prune old automatic backups: {}", ex.getMessage());
    }
  }

  private Instant lastModifiedTimeSafe(Path path) {
    try {
      FileTime ft = Files.getLastModifiedTime(path);
      return ft.toInstant();
    } catch (IOException ignored) {
      return Instant.EPOCH;
    }
  }

  private void writeConfig(BackupScheduleConfig config) {
    Path file = configFilePath();
    try {
      Files.createDirectories(file.getParent());
      byte[] bytes = DesktopBackupArchive.mapper().writerWithDefaultPrettyPrinter().writeValueAsBytes(config);
      Files.write(file, bytes);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to persist backup schedule configuration", ex);
    }
  }

  private Path configFilePath() {
    return desktopBackupService.resolveBackupsDirectory().resolve(CONFIG_FILE);
  }

  private static String normalizeFrequency(String raw) {
    if (!StringUtils.hasText(raw)) {
      return "DAILY";
    }
    return switch (raw.trim().toUpperCase()) {
      case "WEEKLY" -> "WEEKLY";
      case "MONTHLY" -> "MONTHLY";
      default -> "DAILY";
    };
  }

  private static Duration intervalFor(String frequency) {
    return switch (normalizeFrequency(frequency)) {
      case "WEEKLY" -> Duration.ofDays(7);
      case "MONTHLY" -> Duration.ofDays(30);
      default -> Duration.ofDays(1);
    };
  }
}
