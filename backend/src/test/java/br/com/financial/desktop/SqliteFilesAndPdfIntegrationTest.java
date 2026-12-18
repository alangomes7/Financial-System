package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reminder.dto.CreateReminderRequest;
import br.com.financial.reminder.dto.ReminderResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.storage.FileStorageService;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import br.com.financial.support.TestFileFixtures;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

class SqliteFilesAndPdfIntegrationTest extends AbstractSqliteIntegrationTest {

  @Autowired private FileStorageService fileStorageService;

  @Test
  void shouldSupportPdfGenerationPhotoUploadAndReminderAttachmentsOnDesktopSqlite()
      throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Desktop Store Ltda",
                                "contact@desktop.test",
                                "+5511999990000",
                                null,
                                "owner@desktop.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse tokens =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    // 1. Customer profile photo upload on SQLite
    MvcResult custRes =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                "52998224725", "Carlos Desktop", null, "+5511988887777", null))))
            .andExpect(status().isCreated())
            .andReturn();
    CustomerResponse customer =
        objectMapper.readValue(custRes.getResponse().getContentAsString(), CustomerResponse.class);

    byte[] photoBytes = TestFileFixtures.jpegBytes(400);
    mockMvc
        .perform(
            multipart("/api/customers/{id}/photo", customer.id())
                .file(new MockMultipartFile("file", "carlos.jpg", "image/jpeg", photoBytes))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.photo").value("/api/customers/" + customer.id() + "/photo"));

    MvcResult fetchedPhoto =
        mockMvc
            .perform(
                get("/api/customers/{id}/photo", customer.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"))
            .andReturn();
    assertThat(fetchedPhoto.getResponse().getContentAsByteArray()).isEqualTo(photoBytes);

    // 2. Sale creation + Sales Summary PDF on SQLite
    MvcResult prodRes =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest("Mouse Sem Fio", 5, new BigDecimal("150.00")))))
            .andExpect(status().isCreated())
            .andReturn();
    ProductResponse product =
        objectMapper.readValue(prodRes.getResponse().getContentAsString(), ProductResponse.class);

    MvcResult saleRes =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customer.id(),
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(product.id(), 2)),
                                1,
                                LocalDate.now().plusDays(5),
                                30,
                                true))))
            .andExpect(status().isCreated())
            .andReturn();
    SaleResponse sale =
        objectMapper.readValue(saleRes.getResponse().getContentAsString(), SaleResponse.class);

    MvcResult pdfRes =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", sale.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
            .andReturn();
    try (PdfReader reader = new PdfReader(pdfRes.getResponse().getContentAsByteArray())) {
      String text = new PdfTextExtractor(reader).getTextFromPage(1);
      assertThat(text)
          .contains("Desktop Store Ltda")
          .contains("Carlos Desktop")
          .contains("Mouse Sem Fio")
          .contains("300,00");
    }

    // 3. Reminder multipart attachment upload + download + delete on SQLite
    byte[] pdfAttachment = TestFileFixtures.pdfBytes(512);
    MockMultipartFile reqPart =
        new MockMultipartFile(
            "request",
            "",
            MediaType.APPLICATION_JSON_VALUE,
            objectMapper.writeValueAsBytes(
                new CreateReminderRequest(
                    customer.id(),
                    sale.installments().getFirst().id(),
                    NotificationChannel.EXTERNAL,
                    "Lembrete offline com anexo",
                    null,
                    null,
                    false)));
    MockMultipartFile filePart =
        new MockMultipartFile("files", "recibo.pdf", "application/pdf", pdfAttachment);

    MvcResult remRes =
        mockMvc
            .perform(
                multipart("/api/reminders")
                    .file(reqPart)
                    .file(filePart)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.attachments.length()").value(1))
            .andReturn();
    ReminderResponse reminder =
        objectMapper.readValue(remRes.getResponse().getContentAsString(), ReminderResponse.class);
    var attId = reminder.attachments().getFirst().id();
    String storageKey = reminderAttachmentRepository.findById(attId).orElseThrow().getStorageKey();
    assertThat(fileStorageService.exists(storageKey)).isTrue();

    MvcResult attDownload =
        mockMvc
            .perform(
                get("/api/reminders/{id}/attachments/{attId}/content", reminder.id(), attId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(attDownload.getResponse().getContentAsByteArray()).isEqualTo(pdfAttachment);

    mockMvc
        .perform(
            delete("/api/reminders/{id}/attachments/{attId}", reminder.id(), attId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.attachments.length()").value(0));
    assertThat(fileStorageService.exists(storageKey)).isFalse();
  }
}
