package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.entity.CustomerType;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class CancelledOperationDeletionIntegrationTest extends AbstractIntegrationTest {

  @Autowired private ProductRepository productRepository;

  @Test
  void shouldDeleteCancelledReservationAndSalleWhileProtectingNonCancelledAndUnrelatedRecords()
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
                            "Aviario Alpha",
                            "alpha@company.com",
                            "11999990001",
                            null,
                            "alpha@login.com",
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());

    String loginBody =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("alpha@login.com", "CompanyPass123!"))))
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
                            new CreateCustomerRequest(
                                "Cliente Teste",
                                null,
                                "52998224725",
                                "cliente@test.com",
                                "11999990000",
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
                                "Produto Teste", 10, new BigDecimal("100.00")))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ProductResponse product = objectMapper.readValue(productBody, ProductResponse.class);

    // 1. Create an active reservation (PENDING) - must NOT be deletable
    String activeResBody =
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
                                LocalDate.now().plusDays(15),
                                new BigDecimal("200.00"),
                                "Active"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse activeRes =
        objectMapper.readValue(activeResBody, ReservationResponse.class);

    mockMvc
        .perform(
            delete("/api/reservations/{id}", activeRes.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isConflict());

    // 2. Create a Salle, pay, cancel payment, cancel salle, and delete it
    String salleBody =
        mockMvc
            .perform(
                post("/api/reservations/salles")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customer.id(),
                                List.of(new CreateReservationItemRequest(product.id(), 3)),
                                Instant.now(),
                                LocalDate.now().plusDays(10),
                                new BigDecimal("300.00"),
                                "Salle to cancel"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse salle = objectMapper.readValue(salleBody, ReservationResponse.class);

    String paymentBody =
        mockMvc
            .perform(
                post("/api/reservations/{id}/payments", salle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                new BigDecimal("100.00"),
                                PaymentMethod.PIX,
                                Instant.now(),
                                "PAY-1",
                                null,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID paymentId = UUID.fromString(objectMapper.readTree(paymentBody).get("id").asText());

    mockMvc
        .perform(
            post("/api/reservations/{id}/payments/{pid}/cancel", salle.id(), paymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/reservations/{id}/cancel", salle.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());

    // Product cannot be deleted while referenced by cancelled salle or active reservation
    mockMvc
        .perform(
            delete("/api/products/{id}", product.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isConflict());

    // Delete the cancelled salle
    mockMvc
        .perform(
            delete("/api/reservations/{id}", salle.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    // Verify cancelled salle is gone
    mockMvc
        .perform(
            get("/api/reservations/{id}", salle.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNotFound());

    // Active reservation is still intact
    mockMvc
        .perform(
            get("/api/reservations/{id}", activeRes.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());

    // Cancel and delete the active reservation too, then product CAN be permanently deleted
    mockMvc
        .perform(
            post("/api/reservations/{id}/cancel", activeRes.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            delete("/api/reservations/{id}", activeRes.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            delete("/api/products/{id}", product.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    assertThat(productRepository.findById(product.id())).isEmpty();
  }
}
