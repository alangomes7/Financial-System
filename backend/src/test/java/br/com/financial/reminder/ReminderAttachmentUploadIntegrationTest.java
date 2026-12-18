package br.com.financial.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.ReminderAttachmentResponse;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.reminder.entity.ReminderAttachment;
import br.com.financial.storage.FileStorageService;
import br.com.financial.support.AbstractIntegrationTest;
import br.com.financial.support.TestFileFixtures;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

class ReminderAttachmentUploadIntegrationTest extends AbstractIntegrationTest {

  @Autowired private FileStorageService fileStorageService;

  @Test
  void shouldUploadViewDownloadDeleteValidateAndIsolateReminderAttachments() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Company Alpha",
        "alpha@company.com",
        "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Company Beta",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    CustomerResponse alice =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Alice", "+5511999991111");

    byte[] pdfContent = TestFileFixtures.pdfBytes(1024);
    byte[] pngContent = TestFileFixtures.pngBytes(512);

    MockMultipartFile requestPart =
        new MockMultipartFile(
            "request",
            "",
            MediaType.APPLICATION_JSON_VALUE,
            objectMapper.writeValueAsBytes(
                new CreateReminderRequest(
                    alice.id(),
                    null,
                    NotificationChannel.WHATSAPP,
                    "Boleto anexo",
                    null,
                    null,
                    false)));
    MockMultipartFile pdfPart =
        new MockMultipartFile("files", "boleto.pdf", "application/pdf", pdfContent);
    MockMultipartFile pngPart =
        new MockMultipartFile("files", "comprovante.png", "image/png", pngContent);

    // Create reminder with multipart attachments
    MvcResult createRes =
        mockMvc
            .perform(
                multipart("/api/reminders")
                    .file(requestPart)
                    .file(pdfPart)
                    .file(pngPart)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.attachments.length()").value(2))
            .andReturn();

    ReminderResponse created =
        objectMapper.readValue(createRes.getResponse().getContentAsString(), ReminderResponse.class);
    ReminderAttachmentResponse firstAtt = created.attachments().get(0);
    ReminderAttachmentResponse secondAtt = created.attachments().get(1);

    assertThat(firstAtt.fileUrl())
        .isEqualTo("/api/reminders/" + created.id() + "/attachments/" + firstAtt.id() + "/content");

    ReminderAttachment persistedFirst =
        reminderAttachmentRepository.findById(firstAtt.id()).orElseThrow();
    assertThat(persistedFirst.getStorageKey()).isNotBlank();
    assertThat(fileStorageService.exists(persistedFirst.getStorageKey())).isTrue();

    // View inline & download
    MvcResult inlineRes =
        mockMvc
            .perform(
                get("/api/reminders/{id}/attachments/{attId}/content", created.id(), firstAtt.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, Matchers.containsString("inline")))
            .andReturn();
    assertThat(inlineRes.getResponse().getContentAsByteArray()).isEqualTo(pdfContent);

    MvcResult downloadRes =
        mockMvc
            .perform(
                get("/api/reminders/{id}/attachments/{attId}/content", created.id(), secondAtt.id())
                    .param("download", "true")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
            .andExpect(
                header().string(HttpHeaders.CONTENT_DISPOSITION, Matchers.containsString("attachment")))
            .andReturn();
    assertThat(downloadRes.getResponse().getContentAsByteArray()).isEqualTo(pngContent);

    // File larger than 500 KB (e.g., 1 MB) is accepted for reminder attachments (limit is 10 MB)
    MockMultipartFile oneMbPdf =
        new MockMultipartFile(
            "files", "invoice-1mb.pdf", "application/pdf", TestFileFixtures.pdfBytes(1_048_576));
    mockMvc
        .perform(
            multipart("/api/reminders/{id}/attachments", created.id())
                .file(oneMbPdf)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk());

    // Oversized file (> 10 MB) rejected -> 400
    MockMultipartFile oversized =
        new MockMultipartFile(
            "files", "too-big.pdf", "application/pdf", TestFileFixtures.pdfBytes(10_485_761));
    mockMvc
        .perform(
            multipart("/api/reminders/{id}/attachments", created.id())
                .file(oversized)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isBadRequest());

    // Spoofed/invalid file type rejected -> 400
    MockMultipartFile spoofed =
        new MockMultipartFile(
            "files",
            "evil.pdf",
            "application/pdf",
            "not-a-pdf".getBytes(StandardCharsets.UTF_8));
    mockMvc
        .perform(
            multipart("/api/reminders/{id}/attachments", created.id())
                .file(spoofed)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isBadRequest());

    // Cross-tenant Company B cannot view or delete Company A's attachment -> 404
    mockMvc
        .perform(
            get("/api/reminders/{id}/attachments/{attId}/content", created.id(), firstAtt.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            delete("/api/reminders/{id}/attachments/{attId}", created.id(), firstAtt.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Upload additional JPEG attachment to PENDING reminder
    MockMultipartFile jpgPart =
        new MockMultipartFile("files", "extra.jpg", "image/jpeg", TestFileFixtures.jpegBytes(256));
    mockMvc
        .perform(
            multipart("/api/reminders/{id}/attachments", created.id())
                .file(jpgPart)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.attachments.length()").value(3));

    // Delete first attachment -> removes DB record and deletes file from disk
    mockMvc
        .perform(
            delete("/api/reminders/{id}/attachments/{attId}", created.id(), firstAtt.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.attachments.length()").value(2));

    assertThat(reminderAttachmentRepository.findById(firstAtt.id())).isEmpty();
    assertThat(fileStorageService.exists(persistedFirst.getStorageKey())).isFalse();

    // Send reminder -> cannot add or delete attachments after SENT (409 Conflict)
    mockMvc
        .perform(
            post("/api/reminders/{id}/send", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SENT"));

    mockMvc
        .perform(
            multipart("/api/reminders/{id}/attachments", created.id())
                .file(new MockMultipartFile("files", "late.png", "image/png", pngContent))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            delete("/api/reminders/{id}/attachments/{attId}", created.id(), secondAtt.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isConflict());
  }

  private AuthTokenResponse login(String endpoint, String email, String password) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private void createCompany(
      String adminToken, String taxId, String name, String companyEmail, String accountEmail)
      throws Exception {
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            taxId, name, companyEmail, null, null, accountEmail, "CompanyPass123!"))))
        .andExpect(status().isCreated());
  }

  private CustomerResponse createCustomer(String token, String cpf, String name, String whatsapp)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, whatsapp, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }
}
