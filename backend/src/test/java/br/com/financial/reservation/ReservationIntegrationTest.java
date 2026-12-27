package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.dto.UpdateReservationStatusRequest;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.security.TenantContext;
import br.com.financial.support.AbstractIntegrationTest;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class ReservationIntegrationTest extends AbstractIntegrationTest {

  @Autowired private ReservationService reservationService;

  @Test
  void shouldManageFullReservationLifecyclePartialPaymentsPdfAndTenantIsolation()
      throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    UUID companyAId =
        createCompany(
            adminTokens.accessToken(),
            "11222333000181",
            "Aviario Alpha",
            "alpha@company.com",
            "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Aviario Beta",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse companyATokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse companyBTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System Admin cannot access tenant reservations
    mockMvc
        .perform(
            get("/api/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    CustomerResponse customerA =
        createCustomer(companyATokens.accessToken(), "52998224725", "Joao Silva");
    ProductResponse arara =
        createProduct(companyATokens.accessToken(), "Arara Azul", 3, new BigDecimal("6000.00"));

    // Create reservation with agreed price R$ 5,000.00 (different from catalog R$ 6,000.00)
    ReservationResponse created =
        createReservation(
            companyATokens.accessToken(),
            customerA.id(),
            arara.id(),
            1,
            new BigDecimal("5000.00"),
            LocalDate.now().plusDays(30),
            "Reserva com sinal flexivel");

    assertThat(created.status()).isEqualTo(ReservationStatus.PENDING);
    assertThat(created.totalAmount()).isEqualByComparingTo("5000.00");
    assertThat(created.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(created.outstandingBalance()).isEqualByComparingTo("5000.00");

    // Stock deducted on reservation allocation (3 -> 2)
    ProductResponse araraAfterReserve = getProduct(companyATokens.accessToken(), arara.id());
    assertThat(araraAfterReserve.quantity()).isEqualTo(2);

    // Invalid lifecycle transition (PENDING -> PENDING) rejected with 409 Conflict
    mockMvc
        .perform(
            patch("/api/reservations/{id}/status", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationStatusRequest(
                            ReservationStatus.PENDING, null, null))))
        .andExpect(status().isConflict());

    // Flexible partial payments: 500 + 1200 + 300 + 1500 = 3500
    String pay1Id =
        recordPayment(
            companyATokens.accessToken(),
            created.id(),
            new BigDecimal("500.00"),
            PaymentMethod.PIX,
            "PIX-1");
    recordPayment(
        companyATokens.accessToken(),
        created.id(),
        new BigDecimal("1200.00"),
        PaymentMethod.CASH,
        "CASH-2");
    recordPayment(
        companyATokens.accessToken(),
        created.id(),
        new BigDecimal("300.00"),
        PaymentMethod.DEBIT_CARD,
        "DEB-3");
    recordPayment(
        companyATokens.accessToken(),
        created.id(),
        new BigDecimal("1500.00"),
        PaymentMethod.CREDIT_CARD,
        "CC-4");

    mockMvc
        .perform(
            get("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.financialStatus").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.paidAmount").value(3500.0))
        .andExpect(jsonPath("$.outstandingBalance").value(1500.0))
        .andExpect(jsonPath("$.paymentCompletionPercentage").value(70.0))
        .andExpect(jsonPath("$.confirmedPaymentsCount").value(4));

    // Cannot cancel a reservation while confirmed payments exist
    mockMvc
        .perform(
            post("/api/reservations/{id}/cancel", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());

    // Final payment 1500 -> financialStatus PAID while lifecycle remains PENDING until manually transitioned
    recordPayment(
        companyATokens.accessToken(),
        created.id(),
        new BigDecimal("1500.00"),
        PaymentMethod.BANK_TRANSFER,
        "TED-5");

    mockMvc
        .perform(
            get("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.paidAmount").value(5000.0))
        .andExpect(jsonPath("$.outstandingBalance").value(0.0))
        .andExpect(jsonPath("$.paymentCompletionPercentage").value(100.0));

    // Cancelling Payment 1 reverts financialStatus to PARTIALLY_PAID (history preserved)
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments/{paymentId}/cancel", created.id(), pay1Id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new PaymentActionRequest("Estorno combinado"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    mockMvc
        .perform(
            get("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.paidAmount").value(4500.0))
        .andExpect(jsonPath("$.outstandingBalance").value(500.0))
        .andExpect(jsonPath("$.payments.length()").value(5));

    // Cannot reduce totalAmount below paid amount (4500)
    mockMvc
        .perform(
            put("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationRequest(null, new BigDecimal("4000.00"), "Invalid"))))
        .andExpect(status().isConflict());

    // Pay remaining 500 -> PAID (financial status derived from balance) and manually transition PENDING -> CONFIRMED -> SALLE
    recordPayment(
        companyATokens.accessToken(),
        created.id(),
        new BigDecimal("500.00"),
        PaymentMethod.PIX,
        "PIX-6");

    mockMvc
        .perform(
            patch("/api/reservations/{id}/status", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationStatusRequest(
                            ReservationStatus.CONFIRMED, "Confirmada pelo cliente", null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));

    mockMvc
        .perform(
            post("/api/reservations/{id}/status", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationStatusRequest(
                            ReservationStatus.SALLE, "Convertida em venda", null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SALLE"));

    // Invalid reverse transition SALLE -> CONFIRMED rejected with 409 Conflict
    mockMvc
        .perform(
            patch("/api/reservations/{id}/status", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationStatusRequest(
                            ReservationStatus.CONFIRMED, null, null))))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            get("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SALLE"))
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.outstandingBalance").value(0.0));

    // Export Reservation PDF & verify contents
    MvcResult pdfResult =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", created.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
            .andReturn();
    String pdfText = extractPdfText(pdfResult.getResponse().getContentAsByteArray());
    assertThat(pdfResult.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    assertThat(pdfResult.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("Joao Silva - Arara Azul");
    assertThat(pdfText)
        .contains("Aviario Alpha")
        .contains("Joao Silva")
        .contains("Arara Azul")
        .contains("Comprovante de Venda");

    // Multi-tenant isolation: Company B cannot see Company A's reservation or PDF
    mockMvc
        .perform(
            get("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/reservations/{id}/pdf", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Second reservation cancelled -> restores stock back from 2 -> 3
    ReservationResponse resToCancel =
        createReservation(
            companyATokens.accessToken(),
            customerA.id(),
            arara.id(),
            1,
            new BigDecimal("5500.00"),
            null,
            "Reserva cancelada");
    assertThat(getProduct(companyATokens.accessToken(), arara.id()).quantity()).isEqualTo(1);

    mockMvc
        .perform(
            post("/api/reservations/{id}/cancel", resToCancel.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertThat(getProduct(companyATokens.accessToken(), arara.id()).quantity()).isEqualTo(2);

    // Concurrent row-locking test on a third reservation: 4 concurrent 300.00 payments serialize cleanly on the locked reservation row
    ReservationResponse concurrentRes =
        createReservation(
            companyATokens.accessToken(),
            customerA.id(),
            arara.id(),
            1,
            new BigDecimal("1200.00"),
            null,
            "Concorrencia");

    int threads = 4;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> results = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      final int idx = i;
      Callable<Boolean> task =
          () -> {
            ready.countDown();
            start.await();
            TenantContext.setCurrentCompanyId(companyAId);
            try {
              reservationService.registerPayment(
                  concurrentRes.id(),
                  new CreateReservationPaymentRequest(
                      new BigDecimal("300.00"),
                      PaymentMethod.PIX,
                      Instant.now(),
                      "CONC-" + idx,
                      null));
              return true;
            } catch (ConflictException ex) {
              return false;
            } finally {
              TenantContext.clear();
            }
          };
      results.add(pool.submit(task));
    }
    ready.await();
    start.countDown();

    int successCount = 0;
    for (Future<Boolean> f : results) {
      if (f.get()) {
        successCount++;
      }
    }
    pool.shutdown();

    assertThat(successCount).isEqualTo(4);
    mockMvc
        .perform(
            get("/api/reservations/{id}", concurrentRes.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paidAmount").value(1200.0))
        .andExpect(jsonPath("$.outstandingBalance").value(0.0))
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.confirmedPaymentsCount").value(4));
    mockMvc
        .perform(
            get("/api/reservations/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalReservationsCount").value(3))
        .andExpect(jsonPath("$.activeReservationsCount").value(2))
        .andExpect(jsonPath("$.salleCount").value(1))
        .andExpect(jsonPath("$.cancelledCount").value(1));
  }

  private ReservationResponse createReservation(
      String token,
      UUID customerId,
      UUID productId,
      int quantity,
      BigDecimal agreedTotal,
      LocalDate expectedDeliveryDate,
      String notes)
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
                                List.of(new CreateReservationItemRequest(productId, quantity)),
                                Instant.now(),
                                expectedDeliveryDate,
                                agreedTotal,
                                notes))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private String recordPayment(
      String token, UUID reservationId, BigDecimal amount, PaymentMethod method, String ref)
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
                                amount, method, Instant.now(), ref, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
  }

  private ProductResponse getProduct(String token, UUID productId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                get("/api/products/{id}", productId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private CustomerResponse createCustomer(String token, String cpf, String name) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, "+5511999990000", null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(String token, String name, int quantity, BigDecimal price)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest(name, quantity, price))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), ProductResponse.class);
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

  private UUID createCompany(
      String adminAccessToken,
      String taxId,
      String name,
      String companyEmail,
      String accountEmail)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/admin/companies")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCompanyRequest(
                                taxId,
                                name,
                                companyEmail,
                                null,
                                null,
                                accountEmail,
                                "CompanyPass123!"))))
            .andExpect(status().isCreated())
            .andReturn();
    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }

  private static String extractPdfText(byte[] bytes) throws Exception {
    try (PdfReader reader = new PdfReader(bytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int i = 1; i <= reader.getNumberOfPages(); i++) {
        sb.append(extractor.getTextFromPage(i)).append('\n');
      }
      return sb.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }
  }
}
