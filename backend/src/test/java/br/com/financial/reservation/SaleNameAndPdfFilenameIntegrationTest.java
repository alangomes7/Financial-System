package br.com.financial.reservation;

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
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationNameRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SaleNameAndPdfFilenameIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldGenerateDefaultSaleNameSupportCustomNameAndUseItAsPdfFilename() throws Exception {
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
                            "Aviario Name",
                            "name@company.com",
                            "11999990001",
                            null,
                            "name@login.com",
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());

    String loginBody =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("name@login.com", "CompanyPass123!"))))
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
                                "João Silva",
                                null,
                                "52998224725",
                                "joao@test.com",
                                "11999990003",
                                null,
                                null))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    CustomerResponse customer = objectMapper.readValue(customerBody, CustomerResponse.class);

    String p1Body =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest(
                                "Cadeira", 10, new BigDecimal("100.00")))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ProductResponse p1 = objectMapper.readValue(p1Body, ProductResponse.class);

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
                                List.of(new CreateReservationItemRequest(p1.id(), 1)),
                                Instant.parse("2026-12-21T15:00:00Z"),
                                LocalDate.of(2026, 12, 25),
                                new BigDecimal("100.00"),
                                "Initial"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse salle = objectMapper.readValue(salleBody, ReservationResponse.class);

    assertThat(salle.customName()).isFalse();
    assertThat(salle.saleName()).isEqualTo(customer.name() + " - Cadeira - 21-12-2026");

    // PDF uses default automatic name
    MvcResult defaultPdf =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", salle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(defaultPdf.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
        .contains(customer.name() + " - Cadeira - 21-12-2026.pdf");

    // Set custom name with invalid filesystem characters -> sanitized in PDF filename
    String customBody =
        mockMvc
            .perform(
                patch("/api/reservations/{id}/name", salle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new UpdateReservationNameRequest("Pedido / Dezembro: Especial*", true))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse customSalle = objectMapper.readValue(customBody, ReservationResponse.class);
    assertThat(customSalle.customName()).isTrue();
    assertThat(customSalle.saleName()).isEqualTo("Pedido / Dezembro: Especial*");

    MvcResult customPdf =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", salle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(customPdf.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
        .contains("Pedido Dezembro Especial.pdf");

    // Updating sale notes does NOT overwrite custom name
    String updatedBody =
        mockMvc
            .perform(
                put("/api/reservations/{id}", salle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new UpdateReservationRequest(
                                LocalDate.of(2026, 12, 26), new BigDecimal("100.00"), "Updated"))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse afterUpdate = objectMapper.readValue(updatedBody, ReservationResponse.class);
    assertThat(afterUpdate.customName()).isTrue();
    assertThat(afterUpdate.saleName()).isEqualTo("Pedido / Dezembro: Especial*");

    // Restore default automatic name
    String restoredBody =
        mockMvc
            .perform(
                patch("/api/reservations/{id}/name", salle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new UpdateReservationNameRequest(null, false))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    ReservationResponse restored = objectMapper.readValue(restoredBody, ReservationResponse.class);
    assertThat(restored.customName()).isFalse();
    assertThat(restored.saleName()).isEqualTo(customer.name() + " - Cadeira - 21-12-2026");
  }
}
