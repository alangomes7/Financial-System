package br.com.financial.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CompanyAddressDto;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerAddressDto;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.support.AbstractIntegrationTest;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SaleSummaryPdfIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldExportSingleAndFilteredSalesSummaryPdfsAndEnforceTenantIsolation() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Comercio Alpha Ltda",
        "alpha@company.com",
        "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Comercio Beta SA",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System admin forbidden
    mockMvc
        .perform(
            get("/api/sales/summary-pdf")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    CustomerResponse maria =
        createCustomer(alphaTokens.accessToken(), "52998224725", "Maria Alpha");
    CustomerResponse bob =
        createCustomer(betaTokens.accessToken(), "11144477735", "Bob Beta");

    ProductResponse widget =
        createProduct(alphaTokens.accessToken(), "Cadeira Gamer", 10, new BigDecimal("500.00"));

    SaleResponse sale =
        createSale(
            alphaTokens.accessToken(),
            maria.id(),
            widget.id(),
            2,
            LocalDate.now().plusDays(10));

    // Register partial payment against installment 1
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", sale.installments().getFirst().id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("500.00"), PaymentMethod.PIX, null, "PIX-001", null))))
        .andExpect(status().isCreated());

    // Single sale PDF
    MvcResult singleRes =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", sale.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
            .andExpect(
                header()
                    .string(HttpHeaders.CONTENT_DISPOSITION, Matchers.containsString("attachment")))
            .andReturn();

    String singleText = extractPdfText(singleRes.getResponse().getContentAsByteArray());
    assertThat(singleText)
        .contains("Comercio Alpha Ltda")
        .contains("11.222.333/0001-81")
        .contains("Maria Alpha")
        .contains("529.982.247-25")
        .contains("Cadeira Gamer")
        .contains("1.000,00")
        .contains("500,00")
        .contains("Parcialmente Pago")
        .contains("PIX")
        .doesNotContain("Comercio Beta SA")
        .doesNotContain("Bob Beta");

    // Multi-sale filtered summary PDF
    MvcResult summaryRes =
        mockMvc
            .perform(
                get("/api/sales/summary-pdf")
                    .param("customerId", maria.id().toString())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
            .andReturn();

    String summaryText = extractPdfText(summaryRes.getResponse().getContentAsByteArray());
    assertThat(summaryText)
        .contains("Comercio Alpha Ltda")
        .contains("Maria Alpha")
        .contains("Vendas por Status")
        .contains("Parcialmente Pago")
        .doesNotContain("Comercio Beta SA");

    // Cross-tenant isolation: Company B cannot export Company A's sale or customer
    mockMvc
        .perform(
            get("/api/sales/{id}/summary-pdf", sale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            get("/api/sales/summary-pdf")
                .param("customerId", maria.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Company B's own summary PDF only includes Company B info
    MvcResult betaSummaryRes =
        mockMvc
            .perform(
                get("/api/sales/summary-pdf")
                    .param("customerId", bob.id().toString())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
            .andExpect(status().isOk())
            .andReturn();
    String betaText = extractPdfText(betaSummaryRes.getResponse().getContentAsByteArray());
    assertThat(betaText)
        .contains("Comercio Beta SA")
        .contains("Bob Beta")
        .doesNotContain("Comercio Alpha Ltda")
        .doesNotContain("Maria Alpha");
  }

  private static String extractPdfText(byte[] pdfBytes) throws Exception {
    try (PdfReader reader = new PdfReader(pdfBytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int page = 1; page <= reader.getNumberOfPages(); page++) {
        sb.append(extractor.getTextFromPage(page)).append('\n');
      }
      return sb.toString();
    }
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

  private void createCompany(
      String adminToken, String taxId, String name, String companyEmail, String accountEmail)
      throws Exception {
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            taxId,
                            name,
                            companyEmail,
                            "+551133334444",
                            new CompanyAddressDto(
                                "01310100", "Av. Paulista", "100", null, "Centro", "Sao Paulo", "SP"),
                            accountEmail,
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());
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
                            new CreateCustomerRequest(
                                cpf,
                                name,
                                null,
                                "+5511999991111",
                                new CustomerAddressDto(
                                    "01001000", "Rua Teste", "10", null, "Centro", "Sao Paulo", "SP")))))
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
                        objectMapper.writeValueAsString(
                            new CreateProductRequest(name, qty, price))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private SaleResponse createSale(
      String token, java.util.UUID customerId, java.util.UUID productId, int qty, LocalDate dueDate)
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
                                "Pedido teste",
                                List.of(new CreateSaleItemRequest(productId, qty)),
                                2,
                                dueDate,
                                30,
                                true))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }
}
