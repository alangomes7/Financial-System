package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.dto.UpcomingPaymentItemResponse;
import br.com.financial.installment.dto.UpcomingPaymentsPageResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationNameRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class FlexibleInstallmentDueDatesIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldPersistClampedDueDatesRejectInvalidDaysAndPreserveHistoricalDatesOnUpdates()
      throws Exception {
    seedSystemAdmin("admin@flexdue.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@flexdue.com", "AdminPass123!");
    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Aviario Flex Due",
        "flex@due.com",
        "flex-login@due.com");
    AuthTokenResponse tokens =
        login("/api/auth/login", "flex-login@due.com", "CompanyPass123!");

    CustomerResponse customer =
        createCustomer(tokens.accessToken(), "52998224725", "Ana Paula", "+5511999990001");
    ProductResponse product =
        createProduct(tokens.accessToken(), "Calopsita", 20, new BigDecimal("600.00"));

    // Invalid due days (0 and 32) rejected with 400 Bad Request
    for (int invalidDay : List.of(0, 32)) {
      CreateReservationRequest invalidReq =
          new CreateReservationRequest(
              customer.id(),
              List.of(new CreateReservationItemRequest(product.id(), 1)),
              Instant.now(),
              null,
              new BigDecimal("600.00"),
              BigDecimal.ZERO,
              null,
              3,
              LocalDate.of(2027, 1, 15),
              null,
              invalidDay,
              ReservationStatus.SALLE);

      mockMvc
          .perform(
              post("/api/reservations")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(objectMapper.writeValueAsString(invalidReq)))
          .andExpect(status().isBadRequest());
    }

    // Create sale with due day 31 starting 2027-01-31 (6 installments spanning Feb non-leap & Apr)
    CreateReservationRequest day31Req =
        new CreateReservationRequest(
            customer.id(),
            List.of(new CreateReservationItemRequest(product.id(), 1)),
            Instant.now(),
            null,
            new BigDecimal("600.00"),
            BigDecimal.ZERO,
            "Parcelado dia 31",
            6,
            LocalDate.of(2027, 1, 31),
            null,
            31,
            ReservationStatus.SALLE);

    MvcResult createdResult =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(day31Req)))
            .andExpect(status().isCreated())
            .andReturn();
    ReservationResponse created =
        objectMapper.readValue(
            createdResult.getResponse().getContentAsString(), ReservationResponse.class);

    assertThat(created.paymentDay()).isEqualTo(31);
    List<LocalDate> expectedDates2027 =
        List.of(
            LocalDate.of(2027, 1, 31),
            LocalDate.of(2027, 2, 28),
            LocalDate.of(2027, 3, 31),
            LocalDate.of(2027, 4, 30),
            LocalDate.of(2027, 5, 31),
            LocalDate.of(2027, 6, 30));

    assertThat(created.installments())
        .extracting(ReservationInstallmentResponse::dueDate)
        .containsExactlyElementsOf(expectedDates2027);

    // Retrieve installments via /api/installments?saleId=...
    MvcResult listResult =
        mockMvc
            .perform(
                get("/api/installments")
                    .param("saleId", created.id().toString())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isOk())
            .andReturn();
    InstallmentResponse[] listed =
        objectMapper.readValue(
            listResult.getResponse().getContentAsString(), InstallmentResponse[].class);
    assertThat(listed)
        .extracting(InstallmentResponse::dueDate)
        .containsExactlyElementsOf(expectedDates2027);

    // Retrieve via /api/installments/upcoming
    MvcResult upcomingResult =
        mockMvc
            .perform(
                get("/api/installments/upcoming")
                    .param("customerId", customer.id().toString())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isOk())
            .andReturn();
    UpcomingPaymentsPageResponse upcomingPage =
        objectMapper.readValue(
            upcomingResult.getResponse().getContentAsString(), UpcomingPaymentsPageResponse.class);
    assertThat(upcomingPage.items())
        .extracting(UpcomingPaymentItemResponse::dueDate)
        .containsExactlyElementsOf(expectedDates2027);

    // Unrelated updates (notes, delivery date, total amount, sale name, partial payment) must
    // preserve all persisted installment due dates unchanged.
    mockMvc
        .perform(
            put("/api/reservations/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationRequest(
                            LocalDate.of(2027, 2, 10),
                            new BigDecimal("660.00"),
                            "Nota atualizada"))))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            patch("/api/reservations/{id}/name", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationNameRequest("Venda Renomeada", true))))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("110.00"),
                            PaymentMethod.PIX,
                            Instant.now(),
                            "PIX-1",
                            null,
                            created.installments().get(0).id()))))
        .andExpect(status().isCreated());

    MvcResult reloadedResult =
        mockMvc
            .perform(
                get("/api/reservations/{id}", created.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
            .andExpect(status().isOk())
            .andReturn();
    ReservationResponse reloaded =
        objectMapper.readValue(
            reloadedResult.getResponse().getContentAsString(), ReservationResponse.class);
    assertThat(reloaded.installments())
        .extracting(ReservationInstallmentResponse::dueDate)
        .containsExactlyElementsOf(expectedDates2027);

    // Leap year sale: day 31 spanning Feb 2028 (2028-02-29) and day 29
    CreateReservationRequest leapReq =
        new CreateReservationRequest(
            customer.id(),
            List.of(new CreateReservationItemRequest(product.id(), 1)),
            Instant.now(),
            null,
            new BigDecimal("400.00"),
            BigDecimal.ZERO,
            "Leap year 2028",
            4,
            LocalDate.of(2028, 1, 31),
            null,
            31,
            ReservationStatus.SALLE);

    MvcResult leapResult =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(leapReq)))
            .andExpect(status().isCreated())
            .andReturn();
    ReservationResponse leapSale =
        objectMapper.readValue(
            leapResult.getResponse().getContentAsString(), ReservationResponse.class);
    assertThat(leapSale.installments())
        .extracting(ReservationInstallmentResponse::dueDate)
        .containsExactly(
            LocalDate.of(2028, 1, 31),
            LocalDate.of(2028, 2, 29),
            LocalDate.of(2028, 3, 31),
            LocalDate.of(2028, 4, 30));
  }

  private CustomerResponse createCustomer(String token, String cpf, String name, String whatsapp)
      throws Exception {
    MvcResult result =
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
}
