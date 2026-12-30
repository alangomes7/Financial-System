package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentInputRequest;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationInstallmentScheduleRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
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

class FlexibleInstallmentScheduleIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldSupportCustomInstallmentScenariosPartialPaymentIndependenceAndPdfAccuracy()
      throws Exception {
    String token = initDesktopCompany("11222333000181", "Aviário Flexível", "flex@test.com");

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
                                    "Roberto Flex",
                                    null,
                                    "+5511977776666",
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CustomerResponse.class);

    ProductResponse product =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest(
                                    "Arara Vermelha", 10, new BigDecimal("10000.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    // 1. Reject inconsistent custom schedules at creation (negative remaining balance & incomplete)
    CreateReservationRequest invalidExceeding =
        new CreateReservationRequest(
            customer.id(),
            List.of(new CreateReservationItemRequest(product.id(), 1)),
            Instant.now(),
            null,
            new BigDecimal("10000.00"),
            BigDecimal.ZERO,
            "Invalid exceeding",
            2,
            LocalDate.of(2027, 1, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.CUSTOM,
            List.of(
                new ReservationInstallmentInputRequest(
                    new BigDecimal("8000.00"), true, LocalDate.of(2027, 1, 15), "Entrada"),
                new ReservationInstallmentInputRequest(
                    new BigDecimal("5000.00"), true, LocalDate.of(2027, 2, 15), "Final")));
    mockMvc
        .perform(
            post("/api/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidExceeding)))
        .andExpect(status().isBadRequest());

    CreateReservationRequest invalidIncomplete =
        new CreateReservationRequest(
            customer.id(),
            List.of(new CreateReservationItemRequest(product.id(), 1)),
            Instant.now(),
            null,
            new BigDecimal("10000.00"),
            BigDecimal.ZERO,
            "Invalid incomplete",
            2,
            LocalDate.of(2027, 1, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.CUSTOM,
            List.of(
                new ReservationInstallmentInputRequest(
                    new BigDecimal("4000.00"), true, LocalDate.of(2027, 1, 15), "P1"),
                new ReservationInstallmentInputRequest(
                    new BigDecimal("4000.00"), true, LocalDate.of(2027, 2, 15), "P2")));
    mockMvc
        .perform(
            post("/api/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidIncomplete)))
        .andExpect(status().isBadRequest());

    // 2. Create Salle with Scenario E: Custom installments at both ends + 6 automatic in the middle
    List<ReservationInstallmentInputRequest> scenarioEInputs =
        List.of(
            new ReservationInstallmentInputRequest(
                new BigDecimal("500.00"), true, LocalDate.of(2027, 1, 15), "Sinal 1"),
            new ReservationInstallmentInputRequest(
                new BigDecimal("500.00"), true, LocalDate.of(2027, 2, 15), "Sinal 2"),
            new ReservationInstallmentInputRequest(null, false, null, null),
            new ReservationInstallmentInputRequest(null, false, null, null),
            new ReservationInstallmentInputRequest(null, false, null, null),
            new ReservationInstallmentInputRequest(null, false, null, null),
            new ReservationInstallmentInputRequest(null, false, null, null),
            new ReservationInstallmentInputRequest(null, false, null, null),
            new ReservationInstallmentInputRequest(
                new BigDecimal("1500.00"), true, LocalDate.of(2027, 9, 15), "Reforço"),
            new ReservationInstallmentInputRequest(
                new BigDecimal("2000.00"), true, LocalDate.of(2027, 10, 15), "Quitação Final"));

    CreateReservationRequest createReq =
        new CreateReservationRequest(
            customer.id(),
            List.of(new CreateReservationItemRequest(product.id(), 1)),
            Instant.now(),
            null,
            new BigDecimal("10000.00"),
            BigDecimal.ZERO,
            "Venda Scenario E",
            10,
            LocalDate.of(2027, 1, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.CUSTOM,
            scenarioEInputs);

    ReservationResponse created =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.installmentConfigurationMode").value("CUSTOM"))
                .andExpect(jsonPath("$.installments.length()").value(10))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(created.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("500.00"),
            new BigDecimal("500.00"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.65"),
            new BigDecimal("1500.00"),
            new BigDecimal("2000.00"));
    assertThat(created.installments().get(0).manualAmount()).isTrue();
    assertThat(created.installments().get(2).manualAmount()).isFalse();
    assertThat(created.installments().get(9).manualAmount()).isTrue();
    assertThat(created.installments().get(9).description()).isEqualTo("Quitação Final");

    // 3. Payment tracking compatibility:
    // Installment #10 is scheduled at R$ 2,000.00.
    // Register two partial payments of R$ 500.00 each (PIX + CREDIT_CARD).
    // Scheduled installment amount MUST remain R$ 2,000.00 (never overwritten to 500 or 1000!),
    // paidAmount = R$ 1,000.00, outstandingBalance = R$ 1,000.00, status = PARTIALLY_PAID.
    UUID inst10Id = created.installments().get(9).id();

    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("500.00"),
                            PaymentMethod.PIX,
                            Instant.now(),
                            "PIX-P1",
                            "Primeiro pagamento parcial",
                            inst10Id,
                            null,
                            br.com.financial.payment.entity.RemainingBalanceStrategy
                                .KEEP_ON_INSTALLMENT))))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("500.00"),
                            PaymentMethod.CREDIT_CARD,
                            Instant.now(),
                            "CARD-P2",
                            "Segundo pagamento parcial",
                            inst10Id,
                            null,
                            br.com.financial.payment.entity.RemainingBalanceStrategy
                                .KEEP_ON_INSTALLMENT))))
        .andExpect(status().isCreated());

    ReservationResponse afterPartials =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", created.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    ReservationInstallmentResponse inst10After = afterPartials.installments().get(9);
    assertThat(inst10After.amount()).isEqualByComparingTo("2000.00");
    assertThat(inst10After.paidAmount()).isEqualByComparingTo("1000.00");
    assertThat(inst10After.outstandingBalance()).isEqualByComparingTo("1000.00");
    assertThat(inst10After.status().name()).isEqualTo("PARTIALLY_PAID");
    assertThat(afterPartials.payments()).hasSize(2);

    // Also pay Installment #1 (R$ 500.00) in full -> PAID
    UUID inst1Id = created.installments().get(0).id();
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("500.00"),
                            PaymentMethod.CASH,
                            Instant.now(),
                            "CASH-1",
                            "Sinal quitado",
                            inst1Id))))
        .andExpect(status().isCreated());

    // 4. Attempting to pass or modify fully paid / partially paid installments during schedule
    //    reconfiguration must be rejected with 409 Conflict
    UpdateReservationInstallmentScheduleRequest modifyPaidAttempt =
        new UpdateReservationInstallmentScheduleRequest(
            InstallmentConfigurationMode.CUSTOM,
            4,
            LocalDate.of(2027, 1, 15),
            null,
            15,
            List.of(
                new ReservationInstallmentInputRequest(
                    inst1Id, new BigDecimal("500.00"), true, LocalDate.of(2027, 1, 15), "Sinal 1"),
                new ReservationInstallmentInputRequest(null, null, false, null, null),
                new ReservationInstallmentInputRequest(null, null, false, null, null),
                new ReservationInstallmentInputRequest(
                    inst10Id,
                    new BigDecimal("800.00"),
                    true,
                    LocalDate.of(2027, 10, 15),
                    "Quitação Final")));
    mockMvc
        .perform(
            put("/api/reservations/{id}/installments/schedule", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(modifyPaidAttempt)))
        .andExpect(status().isConflict());

    // 5. Reconfigure ONLY the remaining outstanding balance (R$ 10,000.00 - R$ 1,500.00 = R$ 8,500.00)
    //    into 3 new installments (R$ 2,500.00 manual + 2 automatic of R$ 3,000.00 each).
    //    Preserved installments #1 (PAID R$ 500.00) and #10 (settled R$ 1,000.00, original R$ 2,000.00)
    //    must remain preserved automatically at positions 1 and 2 with all 3 payments intact.
    UpdateReservationInstallmentScheduleRequest validReconfig =
        new UpdateReservationInstallmentScheduleRequest(
            InstallmentConfigurationMode.CUSTOM,
            3,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            List.of(
                new ReservationInstallmentInputRequest(
                    null,
                    new BigDecimal("2500.00"),
                    true,
                    LocalDate.of(2027, 2, 15),
                    "Reforço"),
                new ReservationInstallmentInputRequest(
                    null, null, false, LocalDate.of(2027, 3, 15), null),
                new ReservationInstallmentInputRequest(
                    null, null, false, LocalDate.of(2027, 4, 15), null)));

    ReservationResponse reconfigured =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}/installments/schedule", created.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReconfig)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments.length()").value(5))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(reconfigured.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("500.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("2500.00"),
            new BigDecimal("3000.00"),
            new BigDecimal("3000.00"));
    assertThat(reconfigured.installments().get(0).id()).isEqualTo(inst1Id);
    assertThat(reconfigured.installments().get(0).status().name()).isEqualTo("PAID");
    assertThat(reconfigured.installments().get(1).id()).isEqualTo(inst10Id);
    assertThat(reconfigured.installments().get(1).originalAmount()).isEqualByComparingTo("2000.00");
    assertThat(reconfigured.installments().get(1).paidAmount()).isEqualByComparingTo("1000.00");
    assertThat(reconfigured.installments().get(1).outstandingBalance())
        .isEqualByComparingTo("0.00");
    assertThat(reconfigured.installments().get(1).status().name()).isEqualTo("PAID");
    assertThat(reconfigured.payments()).hasSize(3);
    assertThat(reconfigured.paidAmount()).isEqualByComparingTo("1500.00");
    assertThat(reconfigured.outstandingBalance()).isEqualByComparingTo("8500.00");

    // 6. Updating agreed sale total automatically recalculates only open automatic installments and
    //    NEVER overwrites paid (#1=500, #2=1000) or manual (#3=2500) installments.
    //    New total 11,500 - 1,500 paid - 2,500 manual = 7,500 / 2 = 3,750 each.
    ReservationResponse afterTotalChange =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}", created.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationRequest(
                                    null, new BigDecimal("11500.00"), "Valor ajustado"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(afterTotalChange.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("500.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("2500.00"),
            new BigDecimal("3750.00"),
            new BigDecimal("3750.00"));

    // 7. PDF compatibility: verify PDF displays individual custom & auto installment amounts,
    //    descriptions, paid amounts, outstanding balances, and statuses
    MvcResult pdfResult =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", created.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();

    String pdfText = extractText(pdfResult.getResponse().getContentAsByteArray());
    assertThat(pdfText)
        .contains("Parcelas da Venda (5)")
        .contains("Sinal 1")
        .contains("Quitação Final")
        .contains("R$ 500,00")
        .contains("R$ 1.000,00")
        .contains("R$ 2.500,00")
        .contains("R$ 3.750,00")
        .contains("R$ 11.500,00")
        .contains("Pago")
        .contains("Pendente");

    // 8. Backward compatibility: classic equal-installment creation without custom fields still
    //    works identically
    CreateReservationRequest classicEqual =
        new CreateReservationRequest(
            customer.id(),
            List.of(new CreateReservationItemRequest(product.id(), 1)),
            Instant.now(),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            "Classic equal",
            3,
            LocalDate.of(2027, 3, 10),
            null,
            10);

    ReservationResponse equalRes =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(classicEqual)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.installmentConfigurationMode").value("EQUAL"))
                .andExpect(jsonPath("$.installments.length()").value(3))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(equalRes.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("333.34"), new BigDecimal("333.33"), new BigDecimal("333.33"));
    assertThat(equalRes.installments()).noneMatch(ReservationInstallmentResponse::manualAmount);
  }

  private String initDesktopCompany(String taxId, String name, String email) throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                taxId,
                                name,
                                email,
                                "+5511999990000",
                                null,
                                email,
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper
        .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
        .accessToken();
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
