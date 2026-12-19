package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.desktop.dto.BackupInfoResponse;
import br.com.financial.desktop.dto.BackupScheduleConfig;
import br.com.financial.desktop.dto.CreateBackupRequest;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.desktop.dto.InspectBackupRequest;
import br.com.financial.desktop.dto.StageRestoreRequest;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteBackupAndRestoreProtectionIntegrationTest extends AbstractSqliteIntegrationTest {

  private static final String LOGIN_PASSWORD = "StrongPass123!";
  private static final String BACKUP_PASSWORD = "BackupSecret#2026";

  @Test
  void shouldCreateDownloadEncryptInspectScheduleAndProtectRestoreWithPassword() throws Exception {
    String token = initializeCompanyAndLogin();

    // 1. Create unencrypted backup -> descriptive filename + download ZIP
    MvcResult createPlain =
        mockMvc
            .perform(
                post("/api/desktop/backups")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new CreateBackupRequest(null, null))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.encrypted").value(false))
            .andReturn();
    BackupInfoResponse plain =
        objectMapper.readValue(
            createPlain.getResponse().getContentAsString(), BackupInfoResponse.class);
    assertThat(plain.fileName()).startsWith("financial-system-backup-").endsWith(".zip");

    mockMvc
        .perform(
            get("/api/desktop/backups/download")
                .param("fileName", plain.fileName())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/zip"));

    // 2. Create encrypted backup -> encrypted=true
    MvcResult createEnc =
        mockMvc
            .perform(
                post("/api/desktop/backups")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateBackupRequest(null, BACKUP_PASSWORD))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.encrypted").value(true))
            .andReturn();
    BackupInfoResponse encrypted =
        objectMapper.readValue(
            createEnc.getResponse().getContentAsString(), BackupInfoResponse.class);

    // 3. Inspect encrypted backup without password / wrong password -> 400
    mockMvc
        .perform(
            post("/api/desktop/backups/inspect")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new InspectBackupRequest(encrypted.filePath(), null))))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/desktop/backups/inspect")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new InspectBackupRequest(encrypted.filePath(), "WrongKey!"))))
        .andExpect(status().isBadRequest());

    // 4. Inspect encrypted backup with correct password -> 200 & compatible=true
    mockMvc
        .perform(
            post("/api/desktop/backups/inspect")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new InspectBackupRequest(encrypted.filePath(), BACKUP_PASSWORD))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.compatible").value(true))
        .andExpect(jsonPath("$.encrypted").value(true));

    // 5. Stage restore without user password / wrong user password -> 401
    mockMvc
        .perform(
            post("/api/desktop/backups/stage-restore")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new StageRestoreRequest(encrypted.filePath(), null, BACKUP_PASSWORD))))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/desktop/backups/stage-restore")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new StageRestoreRequest(encrypted.filePath(), "WrongPass!", BACKUP_PASSWORD))))
        .andExpect(status().isUnauthorized());

    // 6. Stage restore with valid user password + decryption password -> 200 + safety backup
    mockMvc
        .perform(
            post("/api/desktop/backups/stage-restore")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new StageRestoreRequest(
                            encrypted.filePath(), LOGIN_PASSWORD, BACKUP_PASSWORD))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.safetyBackupPath").isNotEmpty())
        .andExpect(jsonPath("$.backup.compatible").value(true));

    // 7. Automatic backup schedule GET/PUT persists config
    mockMvc
        .perform(
            put("/api/desktop/backups/schedule")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new BackupScheduleConfig(true, "WEEKLY", null, 5, null, null, null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(true))
        .andExpect(jsonPath("$.frequency").value("WEEKLY"))
        .andExpect(jsonPath("$.retentionCount").value(5));

    mockMvc
        .perform(
            get("/api/desktop/backups/schedule")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(true))
        .andExpect(jsonPath("$.frequency").value("WEEKLY"))
        .andExpect(jsonPath("$.retentionCount").value(5));
  }

  private String initializeCompanyAndLogin() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Empresa Backup",
                                "backup@empresa.test",
                                "+5511999990000",
                                null,
                                "backup@login.test",
                                LOGIN_PASSWORD,
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper
        .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
        .accessToken();
  }
}
