package br.com.financial.desktop;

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
import br.com.financial.installment.dto.UpdateInstallmentDueDateRequest;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.dto.UpdateInstallmentScheduleRequest;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteInstallmentScheduleIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldCreatePreserveEditAndRecalculateConfigurableInstallmentSchedules()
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
                                "Parcelas Desktop Ltda",
                                "contato@parcelas.test",
                                "+5511999990000",
                                null,
                                "owner@parcelas.test",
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
                                    "52998224725", "Ana Maria", null, "+5511988887777", null))))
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
                                new CreateProductRequest("Ave Nobre", 10, new BigDecimal("500.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    // 1. Reject invalid paymentDay outside 1..28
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
                            LocalDate.of(2027, 1, 29),
                            null,
                            true,
                            29))))
        .andExpect(status().isBadRequest());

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
                            LocalDate.of(2027, 1, 15),
                            null,
                            true,
                            0))))
        .andExpect(status().isBadRequest());

    // 2. Create 5 installments on day 15 starting 2027-01-15
    SaleResponse sale15 =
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
                                    "Day 15 plan",
                                    List.of(new CreateSaleItemRequest(product.id(), 1)),
                                    5,
                                    LocalDate.of(2027, 1, 15),
                                    null,
                                    true,
                                    15))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentDay").value(15))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);

    assertThat(sale15.installments())
        .extracting(inst -> inst.dueDate())
        .containsExactly(
            LocalDate.of(2027, 1, 15),
            LocalDate.of(2027, 2, 15),
            LocalDate.of(2027, 3, 15),
            LocalDate.of(2027, 4, 15),
            LocalDate.of(2027, 5, 15));

    // 3. Pay installment #1 on a different actual payment date; dueDate remains 2027-01-15
    var firstInst = sale15.installments().get(0);
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", firstInst.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("40.00"),
                            PaymentMethod.PIX,
                            Instant.parse("2027-01-10T14:00:00Z"),
                            "PIX-PART",
                            null))))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            post("/api/installments/{id}/payments", firstInst.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("60.00"),
                            PaymentMethod.CASH,
                            Instant.parse("2027-01-18T14:00:00Z"),
                            "CASH-REST",
                            null))))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            get("/api/installments/{id}", firstInst.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dueDate").value("2027-01-15"))
        .andExpect(jsonPath("$.status").value("PAID"))
        .andExpect(jsonPath("$.paidAmount").value(100.0));

    // 4. Editing single installment #2 due date must NOT affect sibling installments or paymentDay
    var secondInst = sale15.installments().get(1);
    mockMvc
        .perform(
            put("/api/installments/{id}/due-date", secondInst.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateInstallmentDueDateRequest(LocalDate.of(2027, 2, 22)))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dueDate").value("2027-02-22"));

    SaleResponse afterSingleEdit =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/sales/{id}", sale15.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);
    assertThat(afterSingleEdit.paymentDay()).isEqualTo(15);
    assertThat(afterSingleEdit.installments())
        .extracting(inst -> inst.dueDate())
        .containsExactly(
            LocalDate.of(2027, 1, 15),
            LocalDate.of(2027, 2, 22),
            LocalDate.of(2027, 3, 15),
            LocalDate.of(2027, 4, 15),
            LocalDate.of(2027, 5, 15));

    // 5. Explicit recalculation updates open installments (#2..#5) to day 27 while keeping paid #1 intact
    SaleResponse recalculated =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/sales/{id}/installment-schedule", sale15.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateInstallmentScheduleRequest(
                                    LocalDate.of(2027, 2, 27), 27))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentDay").value(27))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);

    assertThat(recalculated.installments())
        .extracting(inst -> inst.dueDate())
        .containsExactly(
            LocalDate.of(2027, 1, 15), // #1 already paid -> preserved
            LocalDate.of(2027, 2, 27),
            LocalDate.of(2027, 3, 27),
            LocalDate.of(2027, 4, 27),
            LocalDate.of(2027, 5, 27));
    assertThat(recalculated.installments().get(0).paidAmount()).isEqualByComparingTo("100.00");

    // 6. Second sale created directly with day 27 across non-leap Feb & year rollover
    SaleResponse sale27 =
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
                                    4,
                                    LocalDate.of(2026, 11, 27),
                                    null,
                                    true,
                                    27))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentDay").value(27))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);

    assertThat(sale27.installments())
        .extracting(inst -> inst.dueDate())
        .containsExactly(
            LocalDate.of(2026, 11, 27),
            LocalDate.of(2026, 12, 27),
            LocalDate.of(2027, 1, 27),
            LocalDate.of(2027, 2, 27));
  }
}
