package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationItemPriceRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteReservationIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldRunCompleteBirdReservationWorkflowWithFlexiblePaymentsAndPdfOnSqlite()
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
                                "Criadouro Desktop Ltda",
                                "contato@criadouro.test",
                                "+5511999990000",
                                null,
                                "owner@criadouro.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse tokens =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);
    String token = tokens.accessToken();

    CustomerResponse customer =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCustomerRequest(
                                    "52998224725",
                                    "Lucas Passaros",
                                    null,
                                    "+5511988887777",
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CustomerResponse.class);

    ProductResponse bird =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest(
                                    "Papagaio Verdadeiro", 4, new BigDecimal("5200.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    // 1. Create reservation for R$ 5,000.00 -> stock 4 -> 3
    ReservationResponse res =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateReservationRequest(
                                    customer.id(),
                                    List.of(new CreateReservationItemRequest(bird.id(), 1)),
                                    Instant.now(),
                                    LocalDate.now().plusDays(20),
                                    new BigDecimal("5000.00"),
                                    "Reserva desktop"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.outstandingBalance").value(5000.0))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertStock(token, bird.id(), 3);

    // 2. Five flexible payments summing R$ 5,000.00 (500 + 1200 + 300 + 1500 + 1500)
    String firstPayId = pay(token, res.id(), "500.00", PaymentMethod.PIX);
    pay(token, res.id(), "1200.00", PaymentMethod.CASH);
    pay(token, res.id(), "300.00", PaymentMethod.DEBIT_CARD);
    pay(token, res.id(), "1500.00", PaymentMethod.CREDIT_CARD);

    // Reject overpayment (> 1500 remaining)
    pay(token, res.id(), "1500.00", PaymentMethod.BANK_TRANSFER);

    mockMvc
        .perform(
            get("/api/reservations/{id}", res.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.paidAmount").value(5000.0))
        .andExpect(jsonPath("$.paymentCompletionPercentage").value(100.0))
        .andExpect(jsonPath("$.confirmedPaymentsCount").value(5));

    // 3. Cancel one payment and pay again -> deliver
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments/{paymentId}/cancel", res.id(), firstPayId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PaymentActionRequest("Ajuste"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    pay(token, res.id(), "500.00", PaymentMethod.PIX);

    mockMvc
        .perform(
            post("/api/reservations/{id}/status", res.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SALLE\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SALLE"))
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.outstandingBalance").value(0.0));

    // 4. Second reservation cancelled restores stock
    ReservationResponse res2 =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateReservationRequest(
                                    customer.id(),
                                    List.of(new CreateReservationItemRequest(bird.id(), 1)),
                                    Instant.now(),
                                    null,
                                    new BigDecimal("5200.00"),
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertStock(token, bird.id(), 2);

    mockMvc
        .perform(
            post("/api/reservations/{id}/cancel", res2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertStock(token, bird.id(), 3);

    // 5. Summary & PDF verification
    mockMvc
        .perform(
            get("/api/reservations/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalReservationsCount").value(2))
        .andExpect(jsonPath("$.activeReservationsCount").value(1))
        .andExpect(jsonPath("$.salleCount").value(1))
        .andExpect(jsonPath("$.cancelledCount").value(1))
        .andExpect(jsonPath("$.totalReceivedAmount").value(5000.0));

    MvcResult pdfResult =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", res.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
            .andReturn();

    try (PdfReader reader = new PdfReader(pdfResult.getResponse().getContentAsByteArray())) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      String text =
          extractor
              .getTextFromPage(1)
              .replace('\u00a0', ' ')
              .replaceAll(" +", " ");
      assertThat(text)
          .contains("Criadouro Desktop Ltda")
          .contains("Lucas Passaros")
          .contains("Papagaio Verdadeiro")
          .contains("R$ 5.000,00")
          .contains("100,00%");
    }
  }

  @Test
  void shouldPersistPerItemFinalUnitPriceAndExposeOnlyFinalPricesOnPdf() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "45997418000153",
                                "Aviario Final Price Ltda",
                                "owner@finalprice.test",
                                null,
                                null,
                                "owner@finalprice.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    String token =
        objectMapper.readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
            .accessToken();

    CustomerResponse customer =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCustomerRequest(
                                    "52998224725", "Mariana Cliente", null, null, null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CustomerResponse.class);

    ProductResponse arara =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest("Arara Azul", 5, new BigDecimal("6000.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    ProductResponse calopsita =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest("Calopsita", 10, new BigDecimal("500.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    // Create direct sale with explicit per-item final unit prices (omit totalAmount to verify auto-sum)
    ReservationResponse created =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateReservationRequest(
                                    customer.id(),
                                    List.of(
                                        new CreateReservationItemRequest(
                                            arara.id(), 1, null, new BigDecimal("5200.00")),
                                        new CreateReservationItemRequest(
                                            calopsita.id(), 2, null, new BigDecimal("450.00"))),
                                    Instant.now(),
                                    null,
                                    null,
                                    BigDecimal.ZERO,
                                    "Venda com precos finais por produto",
                                    2,
                                    LocalDate.now().plusMonths(1),
                                    null,
                                    15,
                                    ReservationStatus.SALLE))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(6100.0))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    ReservationItemResponse araraItem =
        created.items().stream().filter(i -> i.productId().equals(arara.id())).findFirst().orElseThrow();
    ReservationItemResponse calopsitaItem =
        created.items().stream().filter(i -> i.productId().equals(calopsita.id())).findFirst().orElseThrow();
    assertThat(araraItem.unitPrice()).isEqualByComparingTo("6000.00");
    assertThat(araraItem.finalUnitPrice()).isEqualByComparingTo("5200.00");
    assertThat(calopsitaItem.unitPrice()).isEqualByComparingTo("500.00");
    assertThat(calopsitaItem.finalUnitPrice()).isEqualByComparingTo("450.00");

    // Update per-item final unit prices via PUT and confirm reference unitPrice remains unchanged
    ReservationResponse updated =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}", created.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationRequest(
                                    null,
                                    null,
                                    "Preco final ajustado",
                                    null,
                                    null,
                                    null,
                                    null,
                                    null,
                                    null,
                                    List.of(
                                        new UpdateReservationItemPriceRequest(
                                            araraItem.id(), new BigDecimal("5400.00")),
                                        new UpdateReservationItemPriceRequest(
                                            calopsitaItem.id(), new BigDecimal("400.00")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(6200.0))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    ReservationItemResponse updatedArara =
        updated.items().stream().filter(i -> i.productId().equals(arara.id())).findFirst().orElseThrow();
    ReservationItemResponse updatedCalopsita =
        updated.items().stream().filter(i -> i.productId().equals(calopsita.id())).findFirst().orElseThrow();
    assertThat(updatedArara.unitPrice()).isEqualByComparingTo("6000.00");
    assertThat(updatedArara.finalUnitPrice()).isEqualByComparingTo("5400.00");
    assertThat(updatedCalopsita.unitPrice()).isEqualByComparingTo("500.00");
    assertThat(updatedCalopsita.finalUnitPrice()).isEqualByComparingTo("400.00");
    assertThat(updated.installments())
        .extracting(i -> i.amount())
        .containsExactly(new BigDecimal("3100.00"), new BigDecimal("3100.00"));

    // PDF must show unit final prices, row subtotals, and total sum — never catalog reference prices
    MvcResult pdfResult =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", created.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
            .andReturn();

    try (PdfReader reader = new PdfReader(pdfResult.getResponse().getContentAsByteArray())) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      String text =
          extractor
              .getTextFromPage(1)
              .replace('\u00a0', ' ')
              .replaceAll("\\s+", " ");
      assertThat(text)
          .contains("Valor Unitário")
          .contains("Valor Total")
          .contains("R$ 5.400,00")
          .contains("R$ 400,00")
          .contains("R$ 800,00")
          .contains("Total R$ 6.200,00")
          .doesNotContain("Valor de Referência")
          .doesNotContain("6.000,00")
          .doesNotContain("500,00")
          .doesNotContain("7.000,00");
    }
  }

  private String pay(String token, UUID reservationId, String amount, PaymentMethod method)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/reservations/{id}/payments", reservationId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                new BigDecimal(amount), method, Instant.now(), null, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
  }

  private void assertStock(String token, UUID productId, int expectedQty) throws Exception {
    mockMvc
        .perform(
            get("/api/products/{id}", productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(expectedQty));
  }
}
