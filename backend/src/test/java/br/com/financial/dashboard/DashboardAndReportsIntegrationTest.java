package br.com.financial.dashboard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class DashboardAndReportsIntegrationTest extends AbstractIntegrationTest {

  @Autowired private Clock clock;

  @Test
  void shouldGenerateFinancialDashboardMonthlyCustomerHistoryAndInventoryReportsWithTenantIsolation()
      throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Company Alpha",
        "alpha@company.com",
        "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Company Beta",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System Admin cannot access dashboard endpoints
    mockMvc
        .perform(
            get("/api/dashboard/financial-summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    CustomerResponse alice = createCustomer(alphaTokens.accessToken(), "52998224725", "Alice");
    createCustomer(alphaTokens.accessToken(), "11144477735", "Bob");

    // Products: 1 in stock (10 - 2 sold = 8), 1 low stock (5 - 2 sold = 3), 1 out of stock (0), 1 soft-deleted
    ProductResponse laptop =
        createProduct(alphaTokens.accessToken(), "Laptop", 10, new BigDecimal("150.00"));
    ProductResponse mouse =
        createProduct(alphaTokens.accessToken(), "Mouse", 5, new BigDecimal("50.00"));
    createProduct(alphaTokens.accessToken(), "Keyboard", 0, new BigDecimal("80.00"));
    ProductResponse obsolete =
        createProduct(alphaTokens.accessToken(), "Obsolete Cable", 20, new BigDecimal("10.00"));

    mockMvc
        .perform(
            delete("/api/products/{id}", obsolete.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isNoContent());

    LocalDate today = LocalDate.now(clock);
    int reportYear = today.getYear();
    Instant janSaleDate = LocalDate.of(reportYear, 1, 15).atTime(12, 0).toInstant(ZoneOffset.UTC);
    Instant febSaleDate = LocalDate.of(reportYear, 2, 10).atTime(12, 0).toInstant(ZoneOffset.UTC);

    // Sale 1 (CONFIRMED, R$300.00): 2 Laptops (300.00) in Jan, 2 installments:
    // #1 due today-5 (overdue, partially paid R$100), #2 due today+25 (pending R$150)
    SaleResponse sale1 =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            janSaleDate,
            List.of(new CreateSaleItemRequest(laptop.id(), 2)),
            2,
            today.minusDays(5),
            30,
            true);

    UUID inst1Id = sale1.installments().get(0).id();
    registerPayment(
        alphaTokens.accessToken(),
        inst1Id,
        "100.00",
        PaymentMethod.PIX,
        LocalDate.of(reportYear, 1, 20).atTime(14, 0).toInstant(ZoneOffset.UTC));

    // Register and then cancel/refund two payments on inst1 to verify they are excluded from totals
    PaymentResponse cancelledPay =
        registerPayment(
            alphaTokens.accessToken(),
            inst1Id,
            "25.00",
            PaymentMethod.CASH,
            LocalDate.of(reportYear, 1, 21).atTime(14, 0).toInstant(ZoneOffset.UTC));
    mockMvc
        .perform(
            post("/api/payments/{id}/cancel", cancelledPay.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk());

    PaymentResponse refundedPay =
        registerPayment(
            alphaTokens.accessToken(),
            inst1Id,
            "25.00",
            PaymentMethod.CREDIT_CARD,
            LocalDate.of(reportYear, 1, 22).atTime(14, 0).toInstant(ZoneOffset.UTC));
    mockMvc
        .perform(
            post("/api/payments/{id}/refund", refundedPay.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk());

    // Sale 2 (CONFIRMED, R$100.00): 2 Mice (100.00) in Feb, 1 installment paid in full in Feb
    SaleResponse sale2 =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            febSaleDate,
            List.of(new CreateSaleItemRequest(mouse.id(), 2)),
            1,
            LocalDate.of(reportYear, 2, 20),
            null,
            true);
    registerPayment(
        alphaTokens.accessToken(),
        sale2.installments().getFirst().id(),
        "100.00",
        PaymentMethod.BANK_TRANSFER,
        LocalDate.of(reportYear, 2, 18).atTime(10, 0).toInstant(ZoneOffset.UTC));

    // Sale 3 (DRAFT, R$150.00) and Sale 4 (CANCELLED, R$150.00) -> excluded from confirmed metrics
    createSale(
        alphaTokens.accessToken(),
        alice.id(),
        febSaleDate,
        List.of(new CreateSaleItemRequest(laptop.id(), 1)),
        1,
        today.minusDays(2),
        null,
        false);
    SaleResponse sale4 =
        createSale(
            alphaTokens.accessToken(),
            alice.id(),
            febSaleDate,
            List.of(new CreateSaleItemRequest(laptop.id(), 1)),
            1,
            today.minusDays(2),
            null,
            false);
    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", sale4.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk());

    // 1. Financial summary
    // Confirmed sales: 2 (300 + 100 = 400.00), Draft: 1, Cancelled: 1
    // Confirmed payments: 2 (100 + 100 = 200.00)
    // Outstanding balance: 200.00 (50.00 on inst1 + 150.00 on inst2)
    // Overdue: 1 installment (inst1), overdue amount: 50.00
    mockMvc
        .perform(
            get("/api/dashboard/financial-summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.confirmedSalesCount").value(2))
        .andExpect(jsonPath("$.draftSalesCount").value(1))
        .andExpect(jsonPath("$.cancelledSalesCount").value(1))
        .andExpect(jsonPath("$.totalSalesAmount").value(400.00))
        .andExpect(jsonPath("$.confirmedPaymentsCount").value(2))
        .andExpect(jsonPath("$.totalReceivedPayments").value(200.00))
        .andExpect(jsonPath("$.totalOutstandingBalance").value(200.00))
        .andExpect(jsonPath("$.overdueInstallmentsCount").value(1))
        .andExpect(jsonPath("$.overdueAmount").value(50.00));

    // 2. Overdue installments
    mockMvc
        .perform(
            get("/api/dashboard/overdue-installments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].installmentId").value(inst1Id.toString()))
        .andExpect(jsonPath("$[0].customerName").value("Alice"))
        .andExpect(jsonPath("$[0].daysOverdue").value(5))
        .andExpect(jsonPath("$[0].paidAmount").value(100.00))
        .andExpect(jsonPath("$[0].outstandingBalance").value(50.00))
        .andExpect(jsonPath("$[0].status").value("PARTIALLY_PAID"));

    // 3. Monthly financial report
    mockMvc
        .perform(
            get("/api/dashboard/monthly-report")
                .param("year", String.valueOf(reportYear))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.year").value(reportYear))
        .andExpect(jsonPath("$.annualSalesAmount").value(400.00))
        .andExpect(jsonPath("$.annualReceivedAmount").value(200.00))
        .andExpect(jsonPath("$.months.length()").value(12))
        .andExpect(jsonPath("$.months[0].salesCount").value(1))
        .andExpect(jsonPath("$.months[0].totalSalesAmount").value(300.00))
        .andExpect(jsonPath("$.months[0].receivedPaymentsCount").value(1))
        .andExpect(jsonPath("$.months[0].totalReceivedAmount").value(100.00))
        .andExpect(jsonPath("$.months[1].salesCount").value(1))
        .andExpect(jsonPath("$.months[1].totalSalesAmount").value(100.00))
        .andExpect(jsonPath("$.months[1].receivedPaymentsCount").value(1))
        .andExpect(jsonPath("$.months[1].totalReceivedAmount").value(100.00));

    // 4. Inventory report (Laptop qty 8 @ 150 = 1200, Mouse qty 3 @ 50 = 150, Keyboard qty 0 @ 80 = 0)
    // Total products: 3, units: 11, value: 1350.00, outOfStock: 1, lowStock (<= 5): 1
    mockMvc
        .perform(
            get("/api/dashboard/inventory-report")
                .param("lowStockThreshold", "5")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalProducts").value(3))
        .andExpect(jsonPath("$.totalUnitsInStock").value(11))
        .andExpect(jsonPath("$.totalInventoryValue").value(1350.00))
        .andExpect(jsonPath("$.outOfStockCount").value(1))
        .andExpect(jsonPath("$.lowStockCount").value(1))
        .andExpect(jsonPath("$.products[0].name").value("Keyboard"))
        .andExpect(jsonPath("$.products[0].stockStatus").value("OUT_OF_STOCK"))
        .andExpect(jsonPath("$.products[1].name").value("Mouse"))
        .andExpect(jsonPath("$.products[1].stockStatus").value("LOW_STOCK"))
        .andExpect(jsonPath("$.products[2].name").value("Laptop"))
        .andExpect(jsonPath("$.products[2].stockStatus").value("IN_STOCK"));

    // 5. Customer financial history (both before and after soft-deleting customer)
    mockMvc
        .perform(
            get("/api/customers/{id}/financial-history", alice.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.customerName").value("Alice"))
        .andExpect(jsonPath("$.deleted").value(false))
        .andExpect(jsonPath("$.confirmedSalesCount").value(2))
        .andExpect(jsonPath("$.cancelledSalesCount").value(1))
        .andExpect(jsonPath("$.totalSalesAmount").value(400.00))
        .andExpect(jsonPath("$.totalPaidAmount").value(200.00))
        .andExpect(jsonPath("$.totalOutstandingBalance").value(200.00))
        .andExpect(jsonPath("$.overdueInstallmentsCount").value(1))
        .andExpect(jsonPath("$.overdueAmount").value(50.00))
        .andExpect(jsonPath("$.sales.length()").value(4))
        .andExpect(jsonPath("$.payments.length()").value(4));

    mockMvc
        .perform(
            delete("/api/customers/{id}", alice.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/customers/{id}/financial-history", alice.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deleted").value(true))
        .andExpect(jsonPath("$.totalSalesAmount").value(400.00))
        .andExpect(jsonPath("$.totalPaidAmount").value(200.00));

    // 6. Strict tenant isolation: Company Beta sees zeroed dashboard and 404 on Alice's history
    mockMvc
        .perform(
            get("/api/dashboard/financial-summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.confirmedSalesCount").value(0))
        .andExpect(jsonPath("$.totalSalesAmount").value(0.00))
        .andExpect(jsonPath("$.totalReceivedPayments").value(0.00));

    mockMvc
        .perform(
            get("/api/dashboard/inventory-report")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalProducts").value(0));

    mockMvc
        .perform(
            get("/api/customers/{id}/financial-history", alice.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());
  }

  private PaymentResponse registerPayment(
      String token, UUID installmentId, String amount, PaymentMethod method, Instant paymentDate)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/installments/{id}/payments", installmentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreatePaymentRequest(
                                new BigDecimal(amount), method, paymentDate, null, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), PaymentResponse.class);
  }

  private SaleResponse createSale(
      String token,
      UUID customerId,
      Instant saleDate,
      List<CreateSaleItemRequest> items,
      int installmentCount,
      LocalDate firstDueDate,
      Integer intervalDays,
      boolean confirm)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerId,
                                saleDate,
                                BigDecimal.ZERO,
                                null,
                                items,
                                installmentCount,
                                firstDueDate,
                                intervalDays,
                                confirm))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(result.getResponse().getContentAsString(), SaleResponse.class);
  }

  private CustomerResponse createCustomer(String token, String cpf, String name) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, null, null))))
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
