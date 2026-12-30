package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationInstallmentScheduleRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.support.AbstractIntegrationTest;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

class DownPaymentIntegrationTest extends AbstractIntegrationTest {

  @MockitoSpyBean private ReservationInstallmentRepository spyInstallmentRepository;

  private record TestEnv(String token, UUID customerId, UUID productId) {}

  private TestEnv bootstrap(String tag) throws Exception {
    String adminEmail = "admin-" + tag + "@dp.test";
    seedSystemAdmin(adminEmail, "AdminPass123!", true);
    AuthTokenResponse adminTokens = login("/api/admin/auth/login", adminEmail, "AdminPass123!");
    String accountEmail = "owner-" + tag + "@dp.test";
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "11222333000181",
                            "Aviario Entrada",
                            "co-" + tag + "@dp.test",
                            null,
                            null,
                            accountEmail,
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());
    AuthTokenResponse auth = login("/api/auth/login", accountEmail, "CompanyPass123!");

    CustomerResponse cust =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCustomerRequest(
                                    "52998224725", "Cliente Entrada", null, "+5511999992222", null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CustomerResponse.class);

    ProductResponse prod =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest("Ave Entrada", 10, new BigDecimal("1000.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    return new TestEnv(auth.accessToken(), cust.id(), prod.id());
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

  @Test
  void shouldCreatePersistRetryEditReconfigureAndRenderPdfWithDownPayment() throws Exception {
    TestEnv env = bootstrap("main");
    Instant dpDate = Instant.parse("2027-01-10T15:00:00Z");

    CreateReservationRequest req =
        new CreateReservationRequest(
            env.customerId(),
            List.of(new CreateReservationItemRequest(env.productId(), 1)),
            dpDate,
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            "Venda com entrada REST",
            4,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("300.00"),
            PaymentMethod.PIX,
            dpDate,
            "PIX-DP-1",
            "Entrada PIX",
            "retry-key-1");

    ReservationResponse created =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations/salles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paidAmount").value(300.0))
                .andExpect(jsonPath("$.outstandingBalance").value(700.0))
                .andExpect(jsonPath("$.installments.length()").value(4))
                .andExpect(jsonPath("$.payments.length()").value(1))
                .andExpect(jsonPath("$.payments[0].downPayment").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(created.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("175.00"),
            new BigDecimal("175.00"),
            new BigDecimal("175.00"),
            new BigDecimal("175.00"));

    // Idempotent retry returns same sale without duplicating down payment
    ReservationResponse retried =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations/salles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(retried.id()).isEqualTo(created.id());
    assertThat(reservationPaymentRepository.count()).isEqualTo(1);

    // Retrieve payment history via /api/reservations/payments and /api/payments
    mockMvc
        .perform(
            get("/api/reservations/payments")
                .param("reservationId", created.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].downPayment").value(true))
        .andExpect(jsonPath("$[0].amount").value(300.0));

    // Edit sale with same down payment amount -> no duplicate down payment
    ReservationResponse edited =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}", created.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationRequest(
                                    LocalDate.of(2027, 2, 20),
                                    new BigDecimal("1000.00"),
                                    "Editado sem duplicar",
                                    new BigDecimal("300.00"),
                                    PaymentMethod.PIX,
                                    dpDate,
                                    null,
                                    null,
                                    null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(edited.payments()).hasSize(1);
    assertThat(edited.outstandingBalance()).isEqualByComparingTo("700.00");

    // Reconfigure remaining balance (700.00) into 3 installments -> 233.33, 233.33, 233.34
    ReservationResponse reconf =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}/installments/schedule", created.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationInstallmentScheduleRequest(
                                    InstallmentConfigurationMode.EQUAL,
                                    3,
                                    LocalDate.of(2027, 3, 15),
                                    null,
                                    15,
                                    null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(reconf.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("233.33"),
            new BigDecimal("233.33"),
            new BigDecimal("233.34"));
    assertThat(reconf.payments()).hasSize(1);

    // PDF receipt includes "Entrada", down payment amount, and installment amounts
    MvcResult pdfRes =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", created.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
            .andExpect(status().isOk())
            .andReturn();
    String pdfText = extractText(pdfRes.getResponse().getContentAsByteArray());
    assertThat(pdfText)
        .contains("Entrada")
        .contains("R$ 300,00")
        .contains("R$ 233,33")
        .contains("R$ 233,34")
        .contains("R$ 1.000,00");

    // Full upfront down payment creates PAID sale with 0 installments
    CreateReservationRequest fullUpfront =
        new CreateReservationRequest(
            env.customerId(),
            List.of(new CreateReservationItemRequest(env.productId(), 1)),
            dpDate,
            null,
            new BigDecimal("500.00"),
            BigDecimal.ZERO,
            "Pago à vista",
            null,
            null,
            null,
            null,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("500.00"),
            PaymentMethod.CASH,
            dpDate,
            null,
            null,
            null);
    mockMvc
        .perform(
            post("/api/reservations/salles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(fullUpfront)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.outstandingBalance").value(0.0))
        .andExpect(jsonPath("$.installments.length()").value(0));

    // Reject negative and exceeding down payment
    CreateReservationRequest overDp =
        new CreateReservationRequest(
            env.customerId(),
            List.of(new CreateReservationItemRequest(env.productId(), 1)),
            dpDate,
            null,
            new BigDecimal("500.00"),
            BigDecimal.ZERO,
            null,
            null,
            null,
            null,
            null,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("600.00"),
            PaymentMethod.PIX,
            dpDate,
            null,
            null,
            null);
    mockMvc
        .perform(
            post("/api/reservations/salles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(overDp)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void shouldRollbackSaleDownPaymentAndStockWhenInstallmentPersistenceFails() throws Exception {
    TestEnv env = bootstrap("rollback");
    int stockBefore = productRepository.findById(env.productId()).orElseThrow().getQuantity();

    CreateReservationRequest req =
        new CreateReservationRequest(
            env.customerId(),
            List.of(new CreateReservationItemRequest(env.productId(), 2)),
            Instant.now(),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            "Rollback test",
            4,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("300.00"),
            PaymentMethod.PIX,
            Instant.now(),
            "PIX-RB",
            null,
            "rb-key-1");

    doThrow(new RuntimeException("Simulated installment insert failure"))
        .when(spyInstallmentRepository)
        .saveAllAndFlush(anyList());
    try {
      mockMvc
          .perform(
              post("/api/reservations/salles")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(objectMapper.writeValueAsString(req)))
          .andExpect(status().isInternalServerError());
    } finally {
      reset(spyInstallmentRepository);
    }

    assertThat(reservationRepository.count()).isZero();
    assertThat(reservationPaymentRepository.count()).isZero();
    assertThat(reservationInstallmentRepository.count()).isZero();
    assertThat(productRepository.findById(env.productId()).orElseThrow().getQuantity())
        .isEqualTo(stockBefore);
  }

  private static String extractText(byte[] bytes) throws Exception {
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
