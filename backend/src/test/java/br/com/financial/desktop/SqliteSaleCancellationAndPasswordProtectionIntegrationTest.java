package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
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
import br.com.financial.sale.dto.CancelSaleRequest;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteSaleCancellationAndPasswordProtectionIntegrationTest
    extends AbstractSqliteIntegrationTest {

  private static final String LOGIN_EMAIL = "cancel@login.test";
  private static final String PASSWORD = "StrongPass123!";
  private static final String CONFIRMED_PAYMENTS_MESSAGE =
      "This sale cannot be canceled because it has confirmed payments. Review the financial history before proceeding.";

  @Test
  void shouldRequirePasswordBlockConfirmedPaymentsAndCancelCleanly() throws Exception {
    String token = initializeCompanyAndLogin();
    CustomerResponse customer = createCustomer(token, "52998224725", "Cliente Cancelamento");
    ProductResponse product = createProduct(token, "Produto Cancel", 10, new BigDecimal("200.00"));

    // Sale #1: no confirmed payments (2 installments of 100.00)
    SaleResponse sale1 = createSale(token, customer.id(), product.id(), 2);

    // 1. Cancel without password -> 401 Unauthorized
    mockMvc
        .perform(
            post("/api/sales/" + sale1.id() + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isUnauthorized());

    // 2. Cancel with wrong password -> 401 Unauthorized
    mockMvc
        .perform(
            post("/api/sales/" + sale1.id() + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CancelSaleRequest("WrongPass!", "Mistake", true))))
        .andExpect(status().isUnauthorized());

    // 3. Sale #2: has a confirmed payment -> blocked even with valid password (409 Conflict)
    SaleResponse sale2 = createSale(token, customer.id(), product.id(), 2);
    mockMvc
        .perform(
            post("/api/installments/" + sale2.installments().getFirst().id() + "/payments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("50.00"), PaymentMethod.PIX, null, null, null, false))))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            post("/api/sales/" + sale2.id() + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CancelSaleRequest(PASSWORD, "Try cancel", true))))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value(CONFIRMED_PAYMENTS_MESSAGE));

    // 4. Cancel Sale #1 with valid password + reason + excludePendingPayments=true -> 200 OK
    MvcResult cancelRes =
        mockMvc
            .perform(
                post("/api/sales/" + sale1.id() + "/cancel")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CancelSaleRequest(PASSWORD, "Customer requested", true))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CANCELLED"))
            .andReturn();

    SaleResponse cancelledSale =
        objectMapper.readValue(cancelRes.getResponse().getContentAsString(), SaleResponse.class);
    assertThat(cancelledSale.cancelledAt()).isNotNull();
    assertThat(cancelledSale.notes()).contains(LOGIN_EMAIL).contains("Customer requested");
    assertThat(cancelledSale.installments())
        .allSatisfy(inst -> assertThat(inst.amount()).isEqualByComparingTo("0.00"));

    // 5. Default GET /api/sales excludes cancelled sale (only sale2 remains)
    mockMvc
        .perform(get("/api/sales").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(sale2.id().toString()));

    // 6. GET /api/sales?status=CANCELLED returns the cancelled sale
    mockMvc
        .perform(
            get("/api/sales")
                .param("status", "CANCELLED")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(sale1.id().toString()));

    // 7. Direct GET /api/sales/{id} preserves historical access
    mockMvc
        .perform(
            get("/api/sales/" + sale1.id()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
  }

  private String initializeCompanyAndLogin() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Empresa Cancelamento",
                                "cancel@empresa.test",
                                "+5511999990000",
                                null,
                                LOGIN_EMAIL,
                                PASSWORD,
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper
        .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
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

  private SaleResponse createSale(String token, UUID customerId, UUID productId, int installments)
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
                                List.of(new CreateSaleItemRequest(productId, 1)),
                                installments,
                                LocalDate.now().plusDays(15),
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }
}
