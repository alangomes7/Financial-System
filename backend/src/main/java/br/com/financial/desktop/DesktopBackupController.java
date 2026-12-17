package br.com.financial.desktop;

import br.com.financial.desktop.dto.BackupInfoResponse;
import br.com.financial.desktop.dto.CreateBackupRequest;
import br.com.financial.desktop.dto.InspectBackupRequest;
import br.com.financial.desktop.dto.StageRestoreResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("desktop")
@RestController
@RequestMapping("/api/desktop/backups")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class DesktopBackupController {

  private final DesktopBackupService desktopBackupService;

  @GetMapping
  public ResponseEntity<List<BackupInfoResponse>> listBackups() {
    return ResponseEntity.ok(desktopBackupService.listBackups());
  }

  @PostMapping
  public ResponseEntity<BackupInfoResponse> createBackup(
      @RequestBody(required = false) CreateBackupRequest request) {
    String dest = request != null ? request.destinationPath() : null;
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(desktopBackupService.createBackup(dest));
  }

  @PostMapping("/inspect")
  public ResponseEntity<BackupInfoResponse> inspectBackup(
      @Valid @RequestBody InspectBackupRequest request) {
    return ResponseEntity.ok(desktopBackupService.inspectBackup(request.filePath()));
  }

  @PostMapping("/stage-restore")
  public ResponseEntity<StageRestoreResponse> stageRestore(
      @Valid @RequestBody InspectBackupRequest request) {
    return ResponseEntity.ok(desktopBackupService.stageRestore(request.filePath()));
  }
}
