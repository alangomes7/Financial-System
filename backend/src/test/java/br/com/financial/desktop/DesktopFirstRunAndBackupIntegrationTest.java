package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.desktop.dto.BackupInfoResponse;
import br.com.financial.desktop.dto.CreateBackupRequest;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.desktop.dto.InspectBackupRequest;
import br.com.financial.desktop.dto.StageRestoreRequest;
import br.com.financial.desktop.dto.StageRestoreResponse;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class DesktopFirstRunAndBackupIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldCompleteFirstRunSetupAndPreventDuplicateInitialization() throws Exception {
        mockMvc
            .perform(get("/api/desktop/setup/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.initialized").value(false))
            .andExpect(jsonPath("$.schemaVersion").value("18"));

    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Local Store Ltda",
                                "contact@localstore.test",
                                "+5511999990000",
                                null,
                                "owner@localstore.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.accountType").value("COMPANY_ACCOUNT"))
            .andReturn();

    AuthTokenResponse tokens =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    mockMvc
        .perform(get("/api/desktop/setup/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.initialized").value(true));

    // Settings endpoint responds for initialized company
    mockMvc
        .perform(
            get("/api/settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.timezone").value("America/Sao_Paulo"));

    // Second initialization must fail with 409 Conflict
    mockMvc
        .perform(
            post("/api/desktop/setup/initialize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new DesktopFirstRunSetupRequest(
                            "45997418000153",
                            "Second Store",
                            "two@store.test",
                            null,
                            null,
                            "two@store.test",
                            "StrongPass123!",
                            "UTC"))))
        .andExpect(status().isConflict());
  }

  @Test
  void shouldCreateVerifyRejectTamperedAndStageRestoreBackups() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Backup Store",
                                "backup@store.test",
                                null,
                                null,
                                "owner@backup.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse tokens =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    // Insert a customer so backup counts are non-zero
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest("52998224725", "Alice Backup", null, null, null))))
        .andExpect(status().isCreated());

    // Create backup to custom destination
    Path customBackupPath = sqliteBackupsDir.resolve("custom-export.zip");
    MvcResult createRes =
        mockMvc
            .perform(
                post("/api/desktop/backups")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateBackupRequest(customBackupPath.toString()))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.compatible").value(true))
            .andExpect(jsonPath("$.tableCounts.customers").value(1))
            .andReturn();

    BackupInfoResponse createdBackup =
        objectMapper.readValue(
            createRes.getResponse().getContentAsString(), BackupInfoResponse.class);
    assertThat(Files.exists(customBackupPath)).isTrue();

    try (ZipFile zip = new ZipFile(customBackupPath.toFile())) {
      assertThat(zip.getEntry(DesktopBackupArchive.MANIFEST_ENTRY_NAME)).isNotNull();
      assertThat(zip.getEntry(DesktopBackupArchive.DB_ENTRY_NAME)).isNotNull();
    }

    // List backups includes our export
    mockMvc
        .perform(
            get("/api/desktop/backups")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].fileName").value("custom-export.zip"));

    // Inspect valid backup
    mockMvc
        .perform(
            post("/api/desktop/backups/inspect")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new InspectBackupRequest(createdBackup.filePath()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.compatible").value(true))
        .andExpect(jsonPath("$.schemaVersion").value("18"));

    // Tamper with manifest sha256 in a copy -> inspect must fail with 400
    Path tamperedPath = sqliteBackupsDir.resolve("tampered.zip");
    try (ZipFile src = new ZipFile(customBackupPath.toFile());
        ZipOutputStream dst = new ZipOutputStream(Files.newOutputStream(tamperedPath))) {
      dst.putNextEntry(new ZipEntry(DesktopBackupArchive.MANIFEST_ENTRY_NAME));
      dst.write(
          """
          {"productName":"Financial System","appVersion":"0.1.0","schemaVersion":"1","sha256":"0000"}
          """
              .getBytes(StandardCharsets.UTF_8));
      dst.closeEntry();

      ZipEntry dbEntry = src.getEntry(DesktopBackupArchive.DB_ENTRY_NAME);
      dst.putNextEntry(new ZipEntry(DesktopBackupArchive.DB_ENTRY_NAME));
      try (InputStream dbIn = src.getInputStream(dbEntry)) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        dbIn.transferTo(baos);
        dst.write(baos.toByteArray());
      }
      dst.closeEntry();
    }

    mockMvc
        .perform(
            post("/api/desktop/backups/inspect")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new InspectBackupRequest(tamperedPath.toString()))))
        .andExpect(status().isBadRequest());

    // Stage restore creates both a safety backup and .staged-restore.db
    MvcResult stageRes =
        mockMvc
            .perform(
                post("/api/desktop/backups/stage-restore")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new StageRestoreRequest(
                                createdBackup.filePath(), "StrongPass123!", null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.stagedFileName").value(DesktopBackupService.STAGED_RESTORE_FILE))
            .andReturn();

    StageRestoreResponse staged =
        objectMapper.readValue(
            stageRes.getResponse().getContentAsString(), StageRestoreResponse.class);
    assertThat(Files.exists(Path.of(staged.safetyBackupPath()))).isTrue();
    assertThat(Files.exists(sqliteBackupsDir.resolve(DesktopBackupService.STAGED_RESTORE_FILE)))
        .isTrue();
  }
}
