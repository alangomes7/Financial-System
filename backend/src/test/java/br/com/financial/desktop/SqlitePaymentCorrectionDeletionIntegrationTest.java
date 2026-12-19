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
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqlitePaymentCorrectionDeletionIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldPhysicallyDeleteInstallmentAndReservationPaymentsWithoutRecordingCancellations()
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
                                "Correcao Pagamentos Ltda",
                                "contato@correcao.test",
                                "+5511999990000",
                                null,
                                "owner@correcao.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    String token =
        objectMapper
            .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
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
                                    "52998224725",
                                    "Fernanda Correcao",
                                    null,
                                    "+5511988887777",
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
                                new CreateProductRequest("Canario Real", 10, new BigDecimal("200.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    // 1. Confirmed sale with 2 installments of R$ 100.00 each
    SaleResponse sale =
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
                                    "Sale for payment correction",
                                    List.of(new CreateSaleItemRequest(product.id(), 1)),
                                    2,
                                    LocalDate.now().plusDays(15),
                                    null,
                                    true,
                                    15))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);

    UUID firstInstallmentId = sale.installments().get(0).id();

    // Register incorrect payment of R$ 100.00 via CASH -> PAID
    MvcResult payRes =
        mockMvc
            .perform(
                post("/api/installments/{id}/payments", firstInstallmentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreatePaymentRequest(
                                new BigDecimal("100.00"),
                                PaymentMethod.CASH,
                                Instant.now(),
                                "WRONG-REF",
                                "Lancamento incorreto"))))
            .andExpect(status().isCreated())
            .andReturn();
    UUID wrongPaymentId =
        UUID.fromString(
            objectMapper.readTree(payRes.getResponse().getContentAsString()).get("id").asText());

    // Permanently delete the incorrect payment
    mockMvc
        .perform(
            delete("/api/payments/{id}", wrongPaymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    // Verify physical removal and zero CANCELLED rows
    assertThat(paymentRepository.findById(wrongPaymentId)).isEmpty();
    mockMvc
        .perform(
            get("/api/payments/{id}", wrongPaymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/payments")
                .param("status", "CANCELLED")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    // Installment, sale, and dashboard financial summary revert cleanly to unpaid state
    mockMvc
        .perform(
            get("/api/installments/{id}", firstInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.paidAmount").value(0.0))
        .andExpect(jsonPath("$.outstandingBalance").value(100.0));

    mockMvc
        .perform(
            get("/api/sales/{id}", sale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("UNPAID"))
        .andExpect(jsonPath("$.paidAmount").value(0.0))
        .andExpect(jsonPath("$.outstandingBalance").value(200.0));

    mockMvc
        .perform(
            get("/api/dashboard/financial-summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalReceivedPayments").value(0.0))
        .andExpect(jsonPath("$.confirmedPaymentsCount").value(0))
        .andExpect(jsonPath("$.totalOutstandingBalance").value(200.0));

    // Re-register corrected payment on the same installment -> PARTIALLY_PAID
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", firstInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("60.00"),
                            PaymentMethod.PIX,
                            Instant.now(),
                            "PIX-CORRIGIDO",
                            "Valor corrigido"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.paymentMethod").value("PIX"))
        .andExpect(jsonPath("$.amount").value(60.0));

    mockMvc
        .perform(
            get("/api/sales/{id}", sale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.paidAmount").value(60.0))
        .andExpect(jsonPath("$.outstandingBalance").value(140.0));

    // 2. Reservation payment hard delete & status rollback
    ReservationResponse reservation =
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
                                    List.of(new CreateReservationItemRequest(product.id(), 1)),
                                    Instant.now(),
                                    null,
                                    new BigDecimal("300.00"),
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    MvcResult resPay =
        mockMvc
            .perform(
                post("/api/reservations/{id}/payments", reservation.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                new BigDecimal("300.00"),
                                PaymentMethod.CASH,
                                Instant.now(),
                                "ERR",
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    UUID wrongResPayId =
        UUID.fromString(
            objectMapper.readTree(resPay.getResponse().getContentAsString()).get("id").asText());

    mockMvc
        .perform(
            get("/api/reservations/{id}", reservation.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FULLY_PAID"));

    // Delete wrong reservation payment permanently -> status reverts to PENDING, history empty
    mockMvc
        .perform(
            delete("/api/reservations/{id}/payments/{payId}", reservation.id(), wrongResPayId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    assertThat(reservationPaymentRepository.findById(wrongResPayId)).isEmpty();

    mockMvc
        .perform(
            get("/api/reservations/{id}", reservation.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.paidAmount").value(0.0))
        .andExpect(jsonPath("$.outstandingBalance").value(300.0))
        .andExpect(jsonPath("$.payments.length()").value(0));

    // Pay corrected full amount & deliver -> deletion blocked on DELIVERED reservation (409)
    MvcResult correctedResPay =
        mockMvc
            .perform(
                post("/api/reservations/{id}/payments", reservation.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                new BigDecimal("300.00"),
                                PaymentMethod.PIX,
                                Instant.now(),
                                "OK",
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    UUID deliveredPayId =
        UUID.fromString(
            objectMapper
                .readTree(correctedResPay.getResponse().getContentAsString())
                .get("id")
                .asText());

    mockMvc
        .perform(
            post("/api/reservations/{id}/deliver", reservation.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELIVERED"));

    mockMvc
        .perform(
            delete("/api/reservations/{id}/payments/{payId}", reservation.id(), deliveredPayId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isConflict());
  }
}
