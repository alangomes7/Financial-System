package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reconciliation.dto.ApplyCustomerCreditRequest;
import br.com.financial.reconciliation.dto.CustomerCreditResponse;
import br.com.financial.reconciliation.dto.CustomerReconciliationSummaryResponse;
import br.com.financial.reconciliation.entity.CustomerCreditStatus;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationStatusRequest;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class OverpaymentCreditOnCompletionIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldGenerateCustomerCreditWhenOverpaidSalleIsConcludedAndApplyItToAnotherSalle()
      throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    String adminLoginBody =
        mockMvc
            .perform(
                post("/api/admin/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("admin@platform.com", "AdminPass123!"))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String adminToken =
        objectMapper.readValue(adminLoginBody, AuthTokenResponse.class).accessToken();

    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "11222333000181",
                            null,
                            null,
                            null,
                            "Aviario Credit",
                            "credit@company.com",
                            "11999990001",
                            null,
                            "credit@login.com",
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());

    String loginBody =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("credit@login.com", "CompanyPass123!"))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String token = objectMapper.readValue(loginBody, AuthTokenResponse.class).accessToken();

    String customerBody =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new br.com.financial.customer.dto.CreateCustomerRequest(
                                "Cliente Credito",
                                null,
                                "52998224725",
                                "cliente.credito@test.com",
                                "11999990002",
                                null,
                                null))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    CustomerResponse customer = objectMapper.readValue(customerBody, CustomerResponse.class);

    String productBody =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest(
                                "Produto Credito", 10, new BigDecimal("100.00")))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ProductResponse product = objectMapper.readValue(productBody, ProductResponse.class);

    // 1. Create a Reservation (PENDING) of 200.00 and overpay 250.00
    String salle1Body =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customer.id(),
                                List.of(new CreateReservationItemRequest(product.id(), 2)),
                                Instant.now(),
                                LocalDate.now().plusDays(10),
                                new BigDecimal("200.00"),
                                "Overpaid reservation converted to salle"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse salle1 = objectMapper.readValue(salle1Body, ReservationResponse.class);

    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", salle1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("250.00"),
                            PaymentMethod.PIX,
                            Instant.now(),
                            "OVER-1",
                            null,
                            null,
                            false))))
        .andExpect(status().isCreated());

    // 2. Transition the overpaid Reservation to SALLE via PATCH /api/reservations/{id}/status -> generates 50.00 credit on client profile
    mockMvc
        .perform(
            patch("/api/reservations/{id}/status", salle1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationStatusRequest(
                            ReservationStatus.SALLE, "Conclude as Salle", null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SALLE"))
        .andExpect(jsonPath("$.financialStatus").value("PAID"));

    String summaryBody =
        mockMvc
            .perform(
                get("/api/reconciliation/customers/{customerId}", customer.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    CustomerReconciliationSummaryResponse summary =
        objectMapper.readValue(summaryBody, CustomerReconciliationSummaryResponse.class);

    assertThat(summary.credits()).hasSize(1);
    CustomerCreditResponse credit = summary.credits().get(0);
    assertThat(credit.status()).isEqualTo(CustomerCreditStatus.AVAILABLE);
    assertThat(credit.availableAmount()).isEqualByComparingTo("50.00");

    // 3. Create a second Salle of 100.00 and apply the 50.00 credit to it
    String salle2Body =
        mockMvc
            .perform(
                post("/api/reservations/salles")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customer.id(),
                                List.of(new CreateReservationItemRequest(product.id(), 1)),
                                Instant.now(),
                                LocalDate.now().plusDays(10),
                                new BigDecimal("100.00"),
                                "Second salle"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse salle2 = objectMapper.readValue(salle2Body, ReservationResponse.class);

    String appliedBody =
        mockMvc
            .perform(
                post("/api/reconciliation/credits/{creditId}/apply", credit.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new ApplyCustomerCreditRequest(
                                FinancialSourceType.RESERVATION,
                                salle2.id(),
                                null,
                                new BigDecimal("50.00"),
                                "Use credit on salle"))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    CustomerCreditResponse appliedCredit =
        objectMapper.readValue(appliedBody, CustomerCreditResponse.class);

    assertThat(appliedCredit.status()).isEqualTo(CustomerCreditStatus.CONSUMED);
    assertThat(appliedCredit.availableAmount()).isEqualByComparingTo("0.00");

    String salle2AfterBody =
        mockMvc
            .perform(
                get("/api/reservations/{id}", salle2.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse salle2After =
        objectMapper.readValue(salle2AfterBody, ReservationResponse.class);

    assertThat(salle2After.paidAmount()).isEqualByComparingTo("50.00");
    assertThat(salle2After.outstandingBalance()).isEqualByComparingTo("50.00");

    // 4. Overpaying a direct Salle also generates an available customer credit without a /complete step
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", salle2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("80.00"),
                            PaymentMethod.PIX,
                            Instant.now(),
                            "OVER-DIRECT-1",
                            null,
                            null,
                            false))))
        .andExpect(status().isCreated());

    String summaryAfterDirectOverpayBody =
        mockMvc
            .perform(
                get("/api/reconciliation/customers/{customerId}", customer.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    CustomerReconciliationSummaryResponse summaryAfterDirectOverpay =
        objectMapper.readValue(
            summaryAfterDirectOverpayBody, CustomerReconciliationSummaryResponse.class);

    assertThat(summaryAfterDirectOverpay.totalAvailableCredits()).isEqualByComparingTo("30.00");
    assertThat(summaryAfterDirectOverpay.credits()).hasSize(2);
  }
}
