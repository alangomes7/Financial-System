package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.entity.CompanyStatus;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.AddReservationInstallmentRequest;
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

class SqliteInstallmentNumberingIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldScopeInstallmentAndTransactionNumberingPerTransactionAndTenantOnSqlite()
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
                                "Aviario Modelo Ltda",
                                "contato@aviariomodelo.test",
                                "+5511999990000",
                                null,
                                "owner@aviariomodelo.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    String tokenA =
        objectMapper
            .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
            .accessToken();

    CustomerResponse customerA = createCustomer(tokenA, "52998224725", "Mariana Silva");
    ProductResponse birdA =
        createProduct(tokenA, "Calopsita Cara Branca", 10, new BigDecimal("600.00"));

    // 1. Two sales in Company A -> saleNumber = 1 (3 installments) and saleNumber = 2 (2 installments)
    SaleResponse sale1 =
        createSale(tokenA, customerA.id(), birdA.id(), 1, 3, LocalDate.now().minusDays(10));
    assertThat(sale1.saleNumber()).isEqualTo(1);
    assertThat(sale1.installments())
        .extracting(i -> i.installmentNumber() + "/" + i.totalInstallments())
        .containsExactly("1/3", "2/3", "3/3");
    assertThat(sale1.installments()).allMatch(i -> Integer.valueOf(1).equals(i.saleNumber()));

    SaleResponse sale2 =
        createSale(tokenA, customerA.id(), birdA.id(), 1, 2, LocalDate.now().plusDays(15));
    assertThat(sale2.saleNumber()).isEqualTo(2);
    assertThat(sale2.installments())
        .extracting(i -> i.installmentNumber() + "/" + i.totalInstallments())
        .containsExactly("1/2", "2/2");
    assertThat(sale2.installments()).allMatch(i -> Integer.valueOf(2).equals(i.saleNumber()));

    // Register partial payment on Sale #001 Installment 1/3
    UUID sale1Inst1Id = sale1.installments().get(0).id();
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", sale1Inst1Id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("100.00"),
                            PaymentMethod.PIX,
                            Instant.now(),
                            "PIX-S1-P1",
                            "Entrada"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.saleNumber").value(1))
        .andExpect(jsonPath("$.installmentNumber").value(1))
        .andExpect(jsonPath("$.totalInstallments").value(3));

    // Verify /api/installments, /api/payments, /api/dashboard/overdue-installments & customer history
    mockMvc
        .perform(
            get("/api/installments")
                .param("saleId", sale1.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].saleNumber").value(1))
        .andExpect(jsonPath("$[0].installmentNumber").value(1))
        .andExpect(jsonPath("$[0].totalInstallments").value(3))
        .andExpect(jsonPath("$[0].status").value("PARTIALLY_PAID"));

    mockMvc
        .perform(get("/api/payments").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].saleId").value(sale1.id().toString()))
        .andExpect(jsonPath("$[0].saleNumber").value(1))
        .andExpect(jsonPath("$[0].installmentNumber").value(1))
        .andExpect(jsonPath("$[0].totalInstallments").value(3));

    mockMvc
        .perform(
            get("/api/dashboard/overdue-installments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].saleNumber").value(1))
        .andExpect(jsonPath("$[0].installmentNumber").value(1))
        .andExpect(jsonPath("$[0].totalInstallments").value(3));

    mockMvc
        .perform(
            get("/api/customers/{id}/financial-history", customerA.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.payments[0].saleNumber").value(1))
        .andExpect(jsonPath("$.payments[0].installmentNumber").value(1))
        .andExpect(jsonPath("$.payments[0].totalInstallments").value(3));

    // 2. Two reservations in Company A -> reservationNumber = 1 & 2, independent installment sequences
    ReservationResponse res1 =
        createReservation(
            tokenA,
            customerA.id(),
            birdA.id(),
            new BigDecimal("1000.00"),
            2,
            LocalDate.of(2027, 2, 10),
            10);
    assertThat(res1.reservationNumber()).isEqualTo(1);
    assertThat(res1.installments()).hasSize(2);
    assertThat(res1.installments())
        .extracting(i -> i.installmentNumber() + "/" + i.totalInstallments())
        .containsExactly("1/2", "2/2");
    assertThat(res1.installments())
        .allSatisfy(i -> assertThat(i.status()).isEqualTo(InstallmentStatus.PENDING));

    ReservationResponse res2 =
        createReservation(
            tokenA,
            customerA.id(),
            birdA.id(),
            new BigDecimal("800.00"),
            2,
            LocalDate.of(2027, 3, 15),
            15);
    assertThat(res2.reservationNumber()).isEqualTo(2);
    assertThat(res2.installments())
        .extracting(i -> i.installmentNumber() + "/" + i.totalInstallments())
        .containsExactly("1/2", "2/2");

    // 3. Multiple partial payments on Reservation #001 Installment 1/2 (R$ 500.00)
    UUID res1Inst1Id = res1.installments().get(0).id();

    ReservationPaymentResponse resPay1 =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations/{id}/payments", res1.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateReservationPaymentRequest(
                                    new BigDecimal("200.00"),
                                    PaymentMethod.PIX,
                                    Instant.now(),
                                    "R1-P1",
                                    "Primeira parcela parte 1",
                                    res1Inst1Id))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationNumber").value(1))
                .andExpect(jsonPath("$.reservationInstallmentId").value(res1Inst1Id.toString()))
                .andExpect(jsonPath("$.installmentNumber").value(1))
                .andExpect(jsonPath("$.totalInstallments").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationPaymentResponse.class);

    // Status of Installment 1/2 is PARTIALLY_PAID; overpayment against remaining R$ 300.00 is blocked
    mockMvc
        .perform(
            get("/api/reservations/{id}", res1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.installments[0].status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.installments[0].paidAmount").value(200.0))
        .andExpect(jsonPath("$.installments[0].outstandingBalance").value(300.0))
        .andExpect(jsonPath("$.installments[1].status").value("PENDING"));

    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", res1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("350.00"),
                            PaymentMethod.CASH,
                            Instant.now(),
                            null,
                            null,
                            res1Inst1Id))))
        .andExpect(status().isConflict());

    // Complete payment on Installment 1/2 -> PAID
    ReservationPaymentResponse resPay2 =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations/{id}/payments", res1.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateReservationPaymentRequest(
                                    new BigDecimal("300.00"),
                                    PaymentMethod.CASH,
                                    Instant.now(),
                                    "R1-P2",
                                    "Quitacao parcela 1",
                                    res1Inst1Id))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationPaymentResponse.class);

    mockMvc
        .perform(
            get("/api/reservations/{id}", res1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.installments[0].status").value("PAID"))
        .andExpect(jsonPath("$.installments[0].outstandingBalance").value(0.0));

    // Hard-delete resPay2 -> installment 1/2 reverts to PARTIALLY_PAID with resPay1 still linked
    mockMvc
        .perform(
            delete("/api/reservations/{id}/payments/{pid}", res1.id(), resPay2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isNoContent());

    ReservationResponse afterDelete =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", res1.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments[0].installmentNumber").value(1))
                .andExpect(jsonPath("$.installments[0].status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.installments[0].paidAmount").value(200.0))
                .andExpect(jsonPath("$.payments[0].id").value(resPay1.id().toString()))
                .andExpect(jsonPath("$.payments[0].installmentNumber").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(afterDelete.installments()).hasSize(2);

    // 4. Add a 3rd sequential installment to Reservation #001 -> numbered 3/3, keeps existing links
    mockMvc
        .perform(
            post("/api/reservations/{id}/installments", res1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new AddReservationInstallmentRequest(
                            new BigDecimal("250.00"), LocalDate.of(2027, 4, 10)))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.totalAmount").value(1250.0))
        .andExpect(jsonPath("$.installments.length()").value(3))
        .andExpect(jsonPath("$.installments[0].totalInstallments").value(3))
        .andExpect(jsonPath("$.installments[2].installmentNumber").value(3))
        .andExpect(jsonPath("$.installments[2].totalInstallments").value(3))
        .andExpect(jsonPath("$.installments[2].status").value("PENDING"))
        .andExpect(jsonPath("$.payments[0].installmentNumber").value(1))
        .andExpect(jsonPath("$.payments[0].totalInstallments").value(3));

    // 5. Verify Single-Sale PDF & Reservation PDF contain formatted sequence labels
    byte[] salePdfBytes =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", sale1.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String salePdfText = extractPdfText(salePdfBytes);
    assertThat(salePdfText).contains("Venda #001 — Parcela 1/3");
    assertThat(salePdfText).contains("Referência #001");

    byte[] reservationPdfBytes =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", res1.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String reservationPdfText = extractPdfText(reservationPdfBytes);
    assertThat(reservationPdfText).contains("Reserva #001");
    assertThat(reservationPdfText).contains("Reserva #001 — Parcela 1/3");
    assertThat(reservationPdfText).contains("Reserva #001 — Parcela 3/3");

    // 6. Second company (Company B) starts its own per-tenant sequences from #001
    String tokenB = seedSecondCompanyAndLogin();
    CustomerResponse customerB = createCustomer(tokenB, "98765432100", "Carlos Segundo");
    ProductResponse birdB =
        createProduct(tokenB, "Periquito Australiano", 5, new BigDecimal("200.00"));

    SaleResponse saleB1 =
        createSale(tokenB, customerB.id(), birdB.id(), 1, 2, LocalDate.now().plusDays(10));
    assertThat(saleB1.saleNumber()).isEqualTo(1);

    ReservationResponse resB1 =
        createReservation(
            tokenB,
            customerB.id(),
            birdB.id(),
            new BigDecimal("200.00"),
            1,
            LocalDate.of(2027, 5, 5),
            5);
    assertThat(resB1.reservationNumber()).isEqualTo(1);
    assertThat(resB1.installments().get(0).installmentNumber()).isEqualTo(1);
  }

  private String seedSecondCompanyAndLogin() throws Exception {
    Company companyB = new Company();
    companyB.setTaxIdentifier("22333444000155");
    companyB.setName("Aviario Secundario Ltda");
    companyB.setEmail("contato@secundario.test");
    companyB.setStatus(CompanyStatus.ACTIVE);
    companyB = companyRepository.save(companyB);

    CompanyAccount accountB = new CompanyAccount();
    accountB.setCompany(companyB);
    accountB.setEmail("owner@secundario.test");
    accountB.setPasswordHash(passwordEncoder.encode("StrongPass123!"));
    accountB.setEnabled(true);
    companyAccountRepository.save(accountB);

    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("owner@secundario.test", "StrongPass123!"))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper
        .readValue(loginResult.getResponse().getContentAsString(), AuthTokenResponse.class)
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

  private SaleResponse createSale(
      String token,
      UUID customerId,
      UUID productId,
      int qty,
      int installments,
      LocalDate firstDueDate)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerId,
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(productId, qty)),
                                installments,
                                firstDueDate,
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }

  private ReservationResponse createReservation(
      String token,
      UUID customerId,
      UUID productId,
      BigDecimal totalAmount,
      int installments,
      LocalDate firstDueDate,
      int paymentDay)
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
