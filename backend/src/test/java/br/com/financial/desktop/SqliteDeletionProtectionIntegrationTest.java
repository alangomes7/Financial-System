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
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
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

class SqliteDeletionProtectionIntegrationTest extends AbstractSqliteIntegrationTest {

  private static final String PROTECTED_MESSAGE =
      "This record cannot be permanently deleted because it has associated sales, reservations, or historical transactions. You can deactivate it instead.";

  @Test
  void shouldProtectCustomersAndProductsWithHistoryAndAllowDeactivation() throws Exception {
    String token = initializeCompanyAndLogin();

    // 1. Unused customer and product can be deleted normally (204)
    CustomerResponse unusedCustomer = createCustomer(token, "52998224725", "Cliente Sem Uso");
    ProductResponse unusedProduct =
        createProduct(token, "Produto Sem Uso", 5, new BigDecimal("50.00"));

    mockMvc
        .perform(
            delete("/api/customers/" + unusedCustomer.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            delete("/api/products/" + unusedProduct.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    // 2. Customer and product with an associated sale cannot be deleted (409)
    CustomerResponse usedCustomer = createCustomer(token, "11144477735", "Cliente Historico");
    ProductResponse usedProduct =
        createProduct(token, "Produto Historico", 10, new BigDecimal("100.00"));

    SaleResponse sale = createSale(token, usedCustomer.id(), usedProduct.id());

    mockMvc
        .perform(
            delete("/api/customers/" + usedCustomer.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value(PROTECTED_MESSAGE));

    mockMvc
        .perform(
            delete("/api/products/" + usedProduct.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value(PROTECTED_MESSAGE));

    // 3. Deactivation succeeds and marks active=false, hasHistoricalRecords=true
    mockMvc
        .perform(
            post("/api/customers/" + usedCustomer.id() + "/deactivate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false))
        .andExpect(jsonPath("$.hasHistoricalRecords").value(true));

    mockMvc
        .perform(
            post("/api/products/" + usedProduct.id() + "/deactivate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false))
        .andExpect(jsonPath("$.hasHistoricalRecords").value(true));

    // 4. Default listings exclude deactivated records
    mockMvc
        .perform(get("/api/customers").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    mockMvc
        .perform(get("/api/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    // 5. includeInactive=true returns deactivated records for historical lookup
    mockMvc
        .perform(
            get("/api/customers")
                .param("includeInactive", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    mockMvc
        .perform(
            get("/api/products")
                .param("includeInactive", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    // 6. Direct reads of deactivated customer, product, and historical sale remain accessible
    mockMvc
        .perform(
            get("/api/customers/" + usedCustomer.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Cliente Historico"))
        .andExpect(jsonPath("$.active").value(false))
        .andExpect(jsonPath("$.hasHistoricalRecords").value(true));

    mockMvc
        .perform(
            get("/api/products/" + usedProduct.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Produto Historico"))
        .andExpect(jsonPath("$.active").value(false))
        .andExpect(jsonPath("$.hasHistoricalRecords").value(true));

    MvcResult saleRes =
        mockMvc
            .perform(
                get("/api/sales/" + sale.id()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    SaleResponse fetchedSale =
        objectMapper.readValue(saleRes.getResponse().getContentAsString(), SaleResponse.class);
    assertThat(fetchedSale.totalAmount()).isEqualByComparingTo("100.00");
    assertThat(fetchedSale.items()).hasSize(1);
    assertThat(fetchedSale.items().getFirst().productId()).isEqualTo(usedProduct.id());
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
                                "Empresa Protecao",
                                "protecao@empresa.test",
                                "+5511999990000",
                                null,
                                "protecao@login.test",
                                "StrongPass123!",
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

  private SaleResponse createSale(String token, UUID customerId, UUID productId) throws Exception {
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
                                1,
                                LocalDate.now().plusDays(15),
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }
}
