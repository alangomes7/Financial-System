package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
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

class SqlitePaymentNumberingIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldMaintainIndependentPaymentSequencesAcrossReservationsAndSalesWithRecalculation()
      throws Exception {
    String token = initializeDesktopCompany();
    CustomerResponse customer = createCustomer(token, "52998224725", "Joana Pereira");
    ProductResponse product =
        createProduct(token, "Papagaio Verdadeiro", 10, new BigDecimal("900.00"));

    // 1. Reservation #001 (with 2 installments, R$ 1.000,00 total) -> 2 partial payments on Installment 1
    ReservationResponse res1 =
        createReservation(
            token,
            customer.id(),
            product.id(),
            new BigDecimal("1000.00"),
            2,
            LocalDate.of(2027, 5, 10),
            10);
    UUID res1Inst1Id = res1.installments().get(0).id();

    ReservationPaymentResponse res1Pay1 =
        recordReservationPayment(
            token,
            res1.id(),
            res1Inst1Id,
            new BigDecimal("200.00"),
            PaymentMethod.PIX,
            "2026-08-01T10:00:00Z");
    assertThat(res1Pay1.reservationNumber()).isEqualTo(1);
    assertThat(res1Pay1.installmentNumber()).isEqualTo(1);
    assertThat(res1Pay1.totalInstallments()).isEqualTo(2);
    assertThat(res1Pay1.paymentNumber()).isEqualTo(1);
    assertThat(res1Pay1.expectedPayments()).isEqualTo(3); // 1 received + 2 open installments

    ReservationPaymentResponse res1Pay2 =
        recordReservationPayment(
            token,
            res1.id(),
            res1Inst1Id,
            new BigDecimal("300.00"),
            PaymentMethod.CASH,
            "2026-08-05T10:00:00Z");
    assertThat(res1Pay2.installmentNumber()).isEqualTo(1);
    assertThat(res1Pay2.paymentNumber()).isEqualTo(2);
    assertThat(res1Pay2.expectedPayments()).isEqualTo(3); // 2 received on Inst 1 + 1 open Inst 2

    // 2. Reservation #002 (flexible, NO installments) -> independent sequence starting at 1/2 -> 2/3 -> 3/3
    ReservationResponse res2 =
        createReservation(
            token,
            customer.id(),
            product.id(),
            new BigDecimal("600.00"),
            null,
            null,
            null);
    ReservationPaymentResponse res2Pay1 =
        recordReservationPayment(
            token, res2.id(), null, new BigDecimal("100.00"), PaymentMethod.PIX, "2026-08-02T10:00:00Z");
    assertThat(res2Pay1.reservationNumber()).isEqualTo(2);
    assertThat(res2Pay1.paymentNumber()).isEqualTo(1);
    assertThat(res2Pay1.expectedPayments()).isEqualTo(2);

    ReservationPaymentResponse res2Pay2 =
        recordReservationPayment(
            token, res2.id(), null, new BigDecimal("200.00"), PaymentMethod.DEBIT_CARD, "2026-08-06T10:00:00Z");
    assertThat(res2Pay2.paymentNumber()).isEqualTo(2);
    assertThat(res2Pay2.expectedPayments()).isEqualTo(3);

    ReservationPaymentResponse res2Pay3 =
        recordReservationPayment(
            token, res2.id(), null, new BigDecimal("300.00"), PaymentMethod.BANK_TRANSFER, "2026-08-12T10:00:00Z");
    assertThat(res2Pay3.paymentNumber()).isEqualTo(3);
    assertThat(res2Pay3.expectedPayments()).isEqualTo(3);

    // Filtered GET /api/reservations/payments still returns each payment's true N/M inside Reservation #002
    mockMvc
        .perform(
            get("/api/reservations/payments")
                .param("reservationId", res2.id().toString())
                .param("paymentMethod", "DEBIT_CARD")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].reservationNumber").value(2))
        .andExpect(jsonPath("$[0].paymentNumber").value(2))
        .andExpect(jsonPath("$[0].expectedPayments").value(3));

    // Delete middle payment res2Pay2 -> res2Pay1=1/3, res2Pay3=2/3 (recalculated, no gaps)
    mockMvc
        .perform(
            delete("/api/reservations/{id}/payments/{pid}", res2.id(), res2Pay2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/reservations/{id}", res2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.payments.length()").value(2))
        .andExpect(jsonPath("$.payments[0].id").value(res2Pay3.id().toString()))
        .andExpect(jsonPath("$.payments[0].paymentNumber").value(2))
        .andExpect(jsonPath("$.payments[0].expectedPayments").value(3))
        .andExpect(jsonPath("$.payments[1].id").value(res2Pay1.id().toString()))
        .andExpect(jsonPath("$.payments[1].paymentNumber").value(1))
        .andExpect(jsonPath("$.payments[1].expectedPayments").value(3));

    // 3. Sale #001 (3 installments) with 2 partial payments on Installment 1 -> 1/4 & 2/4
    SaleResponse sale1 =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateSaleRequest(
                                    customer.id(),
                                    null,
                                    BigDecimal.ZERO,
                                    null,
                                    List.of(new CreateSaleItemRequest(product.id(), 1)),
                                    3,
                                    LocalDate.now().plusDays(10),
                                    null,
                                    true,
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);
    UUID sale1Inst1Id = sale1.installments().get(0).id();
    UUID sale1Inst2Id = sale1.installments().get(1).id();

    PaymentResponse salePay1 =
        recordSalePayment(
            token, sale1Inst1Id, new BigDecimal("100.00"), PaymentMethod.PIX, "2026-08-03T10:00:00Z");
    assertThat(salePay1.saleNumber()).isEqualTo(1);
    assertThat(salePay1.installmentNumber()).isEqualTo(1);
    assertThat(salePay1.totalInstallments()).isEqualTo(3);
    assertThat(salePay1.paymentNumber()).isEqualTo(1);
    assertThat(salePay1.expectedPayments()).isEqualTo(4); // 1 payment received + 3 open installments

    PaymentResponse salePay2 =
        recordSalePayment(
            token, sale1Inst2Id, new BigDecimal("300.00"), PaymentMethod.CASH, "2026-08-04T10:00:00Z");
    assertThat(salePay2.installmentNumber()).isEqualTo(2);
    assertThat(salePay2.paymentNumber()).isEqualTo(2);
    assertThat(salePay2.expectedPayments()).isEqualTo(4); // 2 received + 2 open (Inst 1 & Inst 3)

    // Deleting salePay1 renumbers salePay2 (full Inst 2) from 2/4 -> 1/3 (1 received + Inst 1 & Inst 3 open)
    mockMvc
        .perform(
            delete("/api/payments/{pid}", salePay1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/payments")
                .param("saleId", sale1.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(salePay2.id().toString()))
        .andExpect(jsonPath("$[0].paymentNumber").value(1))
        .andExpect(jsonPath("$[0].expectedPayments").value(3));

    // 4. Verify PDFs include payment numbering distinct from installment numbering
    byte[] resPdfBytes =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", res1.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String resPdfText = extractPdfText(resPdfBytes);
    assertThat(resPdfText).contains("Reserva #001 — Pagamento 1/3");
    assertThat(resPdfText).contains("Reserva #001 — Pagamento 2/3");
    assertThat(resPdfText).contains("Parcela 1/2");

    byte[] salePdfBytes =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", sale1.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String salePdfText = extractPdfText(salePdfBytes);
    assertThat(salePdfText).contains("Venda #001 — Pagamento 1/3");
    assertThat(salePdfText).contains("Venda #001 — Parcela 1/3");
  }

  private String initializeDesktopCompany() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Aviario Pagamentos Ltda",
                                "contato@aviario.test",
                                "+5511999990000",
                                null,
                                "owner@aviario.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper
        .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
        .accessToken();
  }

  private CustomerResponse createCustomer(String token, String cpf, String name) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, "+5511988887777", null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(String token, String name, int qty, BigDecimal price)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(new CreateProductRequest(name, qty, price))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private ReservationResponse createReservation(
      String token,
      UUID customerId,
      UUID productId,
      BigDecimal totalAmount,
      Integer installments,
      LocalDate firstDueDate,
      Integer paymentDay)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customerId,
                                List.of(new CreateReservationItemRequest(productId, 1)),
                                Instant.now(),
                                null,
                                totalAmount,
                                null,
                                installments,
                                firstDueDate,
                                paymentDay))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private ReservationPaymentResponse recordReservationPayment(
      String token,
      UUID reservationId,
      UUID reservationInstallmentId,
      BigDecimal amount,
      PaymentMethod method,
      String isoDate)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations/{id}/payments", reservationId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                amount,
                                method,
                                Instant.parse(isoDate),
                                "REF",
                                null,
                                reservationInstallmentId))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), ReservationPaymentResponse.class);
  }

  private PaymentResponse recordSalePayment(
      String token, UUID installmentId, BigDecimal amount, PaymentMethod method, String isoDate)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/installments/{id}/payments", installmentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreatePaymentRequest(
                                amount, method, Instant.parse(isoDate), "REF", null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), PaymentResponse.class);
  }

  private static String extractPdfText(byte[] bytes) throws Exception {
    try (PdfReader reader = new PdfReader(bytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        sb.append(extractor.getTextFromPage(p)).append('\n');
      }
      return sb.toString();
    }
  }
}
