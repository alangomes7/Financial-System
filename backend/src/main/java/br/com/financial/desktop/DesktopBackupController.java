package br.com.financial.desktop;

import br.com.financial.desktop.dto.BackupInfoResponse;
import br.com.financial.desktop.dto.BackupScheduleConfig;
import br.com.financial.desktop.dto.CreateBackupRequest;
import br.com.financial.desktop.dto.InspectBackupRequest;
import br.com.financial.desktop.dto.StageRestoreRequest;
import br.com.financial.desktop.dto.StageRestoreResponse;
import jakarta.validation.Valid;
import java.nio.file.Path;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Profile("desktop")
@RestController
@RequestMapping("/api/desktop/backups")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class DesktopBackupController {

  private final DesktopBackupService desktopBackupService;
  private final DesktopBackupScheduleService backupScheduleService;

  @GetMapping
  public ResponseEntity<List<BackupInfoResponse>> listBackups() {
    return ResponseEntity.ok(desktopBackupService.listBackups());
  }

  @PostMapping
  public ResponseEntity<BackupInfoResponse> createBackup(
      @RequestBody(required = false) CreateBackupRequest request) {
    String dest = request != null ? request.destinationPath() : null;
    String encPassword = request != null ? request.encryptionPassword() : null;
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(desktopBackupService.createBackup(dest, encPassword));
  }

  @GetMapping("/download")
  public ResponseEntity<Resource> downloadBackup(@RequestParam String fileName) {
    Path file = desktopBackupService.loadBackupForDownload(fileName);
    Resource resource = new FileSystemResource(file);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/zip"))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(file.getFileName().toString()).build().toString())
        .body(resource);
  }

  @PostMapping("/inspect")
  public ResponseEntity<BackupInfoResponse> inspectBackup(
      @Valid @RequestBody InspectBackupRequest request) {
    return ResponseEntity.ok(
        desktopBackupService.inspectBackup(request.filePath(), request.encryptionPassword()));
  }

  @PostMapping("/stage-restore")
  public ResponseEntity<StageRestoreResponse> stageRestore(
      @Valid @RequestBody StageRestoreRequest request) {
    return ResponseEntity.ok(desktopBackupService.stageRestore(request));
  }

  @GetMapping("/schedule")
  public ResponseEntity<BackupScheduleConfig> getSchedule() {
    return ResponseEntity.ok(backupScheduleService.getConfig());
  }

  @PutMapping("/schedule")
  public ResponseEntity<BackupScheduleConfig> updateSchedule(
      @RequestBody BackupScheduleConfig config) {
    return ResponseEntity.ok(backupScheduleService.saveConfig(config));
  }
}
