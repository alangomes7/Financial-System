package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.dto.UpdateProductRequest;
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

class SqliteSaleCustomPricingIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldPersistSaleSpecificUnitPricesIndependentlyOfProductPrice() throws Exception {
    String token = initializeCompanyAndLogin();
    CustomerResponse customer = createCustomer(token, "52998224725", "Cliente Preco Customizado");
    ProductResponse product = createProduct(token, "Produto Base", 10, new BigDecimal("100.00"));

    // Create sale with two items using sale-specific prices (higher and lower than registered 100.00)
    SaleResponse created =
        createSale(
            token,
            customer.id(),
            List.of(
                new CreateSaleItemRequest(product.id(), 2, new BigDecimal("125.50")),
                new CreateSaleItemRequest(product.id(), 1, new BigDecimal("80.00"))));

    assertThat(created.items()).hasSize(2);
    assertThat(created.items().get(0).unitPrice()).isEqualByComparingTo("125.50");
    assertThat(created.items().get(0).subtotal()).isEqualByComparingTo("251.00");
    assertThat(created.items().get(1).unitPrice()).isEqualByComparingTo("80.00");
    assertThat(created.items().get(1).subtotal()).isEqualByComparingTo("80.00");
    assertThat(created.totalAmount()).isEqualByComparingTo("331.00");
    assertThat(created.installments()).hasSize(1);
    assertThat(created.installments().getFirst().amount()).isEqualByComparingTo("331.00");

    // Verify product's registered price was NOT modified
    ProductResponse productAfterSale = getProduct(token, product.id());
    assertThat(productAfterSale.price()).isEqualByComparingTo("100.00");

    // Update product's registered price to 999.00
    mockMvc
        .perform(
            put("/api/products/" + product.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateProductRequest("Produto Base", new BigDecimal("999.00")))))
        .andExpect(status().isOk());

    // Historical sale must still retain original agreed prices and totals
    SaleResponse historicalSale = getSale(token, created.id());
    assertThat(historicalSale.items()).hasSize(2);
    assertThat(historicalSale.items())
        .anySatisfy(
            item -> {
              assertThat(item.unitPrice()).isEqualByComparingTo("125.50");
              assertThat(item.subtotal()).isEqualByComparingTo("251.00");
            })
        .anySatisfy(
            item -> {
              assertThat(item.unitPrice()).isEqualByComparingTo("80.00");
              assertThat(item.subtotal()).isEqualByComparingTo("80.00");
            });
    assertThat(historicalSale.totalAmount()).isEqualByComparingTo("331.00");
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
                                "Empresa Preco Customizado",
                                "preco@empresa.test",
                                "+5511999990000",
                                null,
                                "preco@login.test",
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

  private ProductResponse getProduct(String token, UUID productId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                get("/api/products/" + productId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private SaleResponse createSale(
      String token, UUID customerId, List<CreateSaleItemRequest> items) throws Exception {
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
                                items,
                                1,
                                LocalDate.now().plusDays(15),
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }

  private SaleResponse getSale(String token, UUID saleId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(get("/api/sales/" + saleId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }
}
