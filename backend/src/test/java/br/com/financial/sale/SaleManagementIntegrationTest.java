package br.com.financial.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.common.exception.InsufficientStockException;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.dto.UpdateProductRequest;
import br.com.financial.product.entity.Product;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.service.SaleService;
import br.com.financial.security.TenantContext;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SaleManagementIntegrationTest extends AbstractIntegrationTest {

  @Autowired private SaleService saleService;

  @Test
  void shouldManageSaleLifecycleCalculationsInstallmentsStockAndTenantIsolation()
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

    AuthTokenResponse companyATokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse companyBTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System Admin cannot access sales or installments
    mockMvc
        .perform(
            get("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/installments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    CustomerResponse customerA = createCustomer(companyATokens.accessToken(), "52998224725", "Alice");
    CustomerResponse customerB = createCustomer(companyBTokens.accessToken(), "11144477735", "Bob");

    ProductResponse laptop =
        createProduct(companyATokens.accessToken(), "Laptop", 5, new BigDecimal("100.00"));
    ProductResponse mouse =
        createProduct(companyATokens.accessToken(), "Mouse", 10, new BigDecimal("25.00"));

    // Discount exceeding subtotal -> 400
    mockMvc
        .perform(
            post("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateSaleRequest(
                            customerA.id(),
                            null,
                            new BigDecimal("250.00"),
                            null,
                            List.of(new CreateSaleItemRequest(laptop.id(), 2)),
                            1,
                            LocalDate.of(2026, 6, 1),
                            null,
                            false))))
        .andExpect(status().isBadRequest());

    // Create DRAFT sale: 2 * 100.00 + 2 * 25.00 - 50.00 discount = 200.00 total across 3 installments
    MvcResult draftResult =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerA.id(),
                                null,
                                new BigDecimal("50.00"),
                                "First order",
                                List.of(
                                    new CreateSaleItemRequest(laptop.id(), 2),
                                    new CreateSaleItemRequest(mouse.id(), 2)),
                                3,
                                LocalDate.of(2026, 6, 15),
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("DRAFT"))
            .andExpect(jsonPath("$.totalAmount").value(200.00))
            .andExpect(jsonPath("$.discountAmount").value(50.00))
            .andExpect(jsonPath("$.items.length()").value(2))
            .andExpect(jsonPath("$.installments.length()").value(3))
            .andExpect(jsonPath("$.installments[0].amount").value(66.67))
            .andExpect(jsonPath("$.installments[1].amount").value(66.67))
            .andExpect(jsonPath("$.installments[2].amount").value(66.66))
            .andReturn();

    SaleResponse draftSale =
        objectMapper.readValue(
            draftResult.getResponse().getContentAsString(), SaleResponse.class);

    // Draft does NOT deduct stock yet
    mockMvc
        .perform(
            get("/api/products/{id}", laptop.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(5));

    // Confirm sale -> deducts stock and creates SALE stock_movements linked to saleId
    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));

    mockMvc
        .perform(
            get("/api/products/{id}", laptop.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(3));

    mockMvc
        .perform(
            get("/api/products/{id}", mouse.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(8));

    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", laptop.id().toString())
                .param("movementType", "SALE")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].saleId").value(draftSale.id().toString()))
        .andExpect(jsonPath("$[0].previousQuantity").value(5))
        .andExpect(jsonPath("$[0].quantityChange").value(-2))
        .andExpect(jsonPath("$[0].newQuantity").value(3));

    // Confirming an already CONFIRMED sale -> 409 Conflict
    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());

    // Update Laptop name/price and soft-delete Mouse: historical sale_items snapshots stay intact
    mockMvc
        .perform(
            put("/api/products/{id}", laptop.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateProductRequest("Laptop Renamed", new BigDecimal("999.00")))))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            delete("/api/products/{id}", mouse.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/sales/{id}", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[?(@.productId == '%s')].productName", laptop.id()).value("Laptop"))
        .andExpect(jsonPath("$.items[?(@.productId == '%s')].unitPrice", laptop.id()).value(100.00))
        .andExpect(jsonPath("$.items[?(@.productId == '%s')].productName", mouse.id()).value("Mouse"))
        .andExpect(jsonPath("$.items[?(@.productId == '%s')].unitPrice", mouse.id()).value(25.00));

    // Cancel CONFIRMED sale -> restores stock (even for soft-deleted Mouse) and creates CANCELLATION movements
    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"))
        .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

    mockMvc
        .perform(
            get("/api/products/{id}", laptop.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(5));

    Product restoredMouse = productRepository.findById(mouse.id()).orElseThrow();
    assertThat(restoredMouse.getQuantity()).isEqualTo(10);

    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", laptop.id().toString())
                .param("movementType", "CANCELLATION")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].saleId").value(draftSale.id().toString()))
        .andExpect(jsonPath("$[0].quantityChange").value(2))
        .andExpect(jsonPath("$[0].newQuantity").value(5));

    // Double cancel or confirm after cancel -> 409 Conflict
    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());
    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());

    // One-step confirm=true creation with insufficient stock rolls back completely -> 409 Conflict
    mockMvc
        .perform(
            post("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateSaleRequest(
                            customerA.id(),
                            null,
                            BigDecimal.ZERO,
                            null,
                            List.of(new CreateSaleItemRequest(laptop.id(), 6)),
                            1,
                            LocalDate.of(2026, 7, 1),
                            null,
                            true))))
        .andExpect(status().isConflict());

    // Only the cancelled sale exists for Company A (rolled-back sale did not persist)
    mockMvc
        .perform(
            get("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));

    // One-step confirm=true creation with valid stock -> CONFIRMED & stock deducted
    MvcResult instantSaleResult =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerA.id(),
                                null,
                                BigDecimal.ZERO,
                                "Instant sale",
                                List.of(new CreateSaleItemRequest(laptop.id(), 2)),
                                2,
                                LocalDate.of(2026, 7, 1),
                                30,
                                true))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("CONFIRMED"))
            .andExpect(jsonPath("$.installments[1].dueDate").value("2026-07-31"))
            .andReturn();
    SaleResponse instantSale =
        objectMapper.readValue(
            instantSaleResult.getResponse().getContentAsString(), SaleResponse.class);

    // Draft sale can be cancelled without creating CANCELLATION stock movement
    MvcResult draftToCancelResult =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerA.id(),
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(laptop.id(), 1)),
                                1,
                                LocalDate.of(2026, 7, 1),
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    SaleResponse draftToCancel =
        objectMapper.readValue(
            draftToCancelResult.getResponse().getContentAsString(), SaleResponse.class);

    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", draftToCancel.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    // Tenant isolation: Company B cannot view/confirm/cancel Company A's sale, query its installments, or create sale using Company A customer/product
    mockMvc
        .perform(
            get("/api/sales/{id}", instantSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", instantSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", instantSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            get("/api/installments")
                .param("saleId", instantSale.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateSaleRequest(
                            customerA.id(),
                            null,
                            BigDecimal.ZERO,
                            null,
                            List.of(new CreateSaleItemRequest(laptop.id(), 1)),
                            1,
                            LocalDate.of(2026, 7, 1),
                            null,
                            false))))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateSaleRequest(
                            customerB.id(),
                            null,
                            BigDecimal.ZERO,
                            null,
                            List.of(new CreateSaleItemRequest(laptop.id(), 1)),
                            1,
                            LocalDate.of(2026, 7, 1),
                            null,
                            false))))
        .andExpect(status().isNotFound());
  }

  @Test
  void shouldPreventOversellWhenTwoConcurrentSalesConfirmSameProduct() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");
    UUID companyId =
        createCompany(
            adminTokens.accessToken(),
            "11222333000181",
            "Company Alpha",
            "alpha@company.com",
            "alpha@login.com");
    AuthTokenResponse companyATokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");

    CustomerResponse customer =
        createCustomer(companyATokens.accessToken(), "52998224725", "Alice");
    ProductResponse product =
        createProduct(companyATokens.accessToken(), "Scarce Product", 5, new BigDecimal("50.00"));

    SaleResponse sale1 = createDraftSale(companyATokens.accessToken(), customer.id(), product.id(), 4);
    SaleResponse sale2 = createDraftSale(companyATokens.accessToken(), customer.id(), product.id(), 4);

    CountDownLatch readyLatch = new CountDownLatch(2);
    CountDownLatch startLatch = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);

    try {
      Callable<Throwable> confirmTask1 =
          () -> confirmInTenantContext(companyId, sale1.id(), readyLatch, startLatch);
      Callable<Throwable> confirmTask2 =
          () -> confirmInTenantContext(companyId, sale2.id(), readyLatch, startLatch);

      Future<Throwable> f1 = executor.submit(confirmTask1);
      Future<Throwable> f2 = executor.submit(confirmTask2);

      readyLatch.await();
      startLatch.countDown();

      List<Throwable> outcomes = new ArrayList<>();
      outcomes.add(f1.get());
      outcomes.add(f2.get());

      assertThat(outcomes.stream().filter(t -> t == null).count()).isEqualTo(1);
      assertThat(outcomes.stream().filter(InsufficientStockException.class::isInstance).count())
          .isEqualTo(1);

      Product updatedProduct = productRepository.findById(product.id()).orElseThrow();
      assertThat(updatedProduct.getQuantity()).isEqualTo(1);

      List<Sale> sales = saleRepository.findAllByCompanyIdOrderBySaleDateDescCreatedAtDesc(companyId);
      assertThat(sales.stream().filter(s -> s.getStatus() == SaleStatus.CONFIRMED).count())
          .isEqualTo(1);
      assertThat(sales.stream().filter(s -> s.getStatus() == SaleStatus.DRAFT).count())
          .isEqualTo(1);

      List<StockMovement> saleMovements =
          stockMovementRepository.findAllByCompanyIdAndProductIdAndMovementTypeOrderByCreatedAtDesc(
              companyId, product.id(), StockMovementType.SALE);
      assertThat(saleMovements).hasSize(1);
      assertThat(saleMovements.getFirst().getNewQuantity()).isEqualTo(1);
    } finally {
      executor.shutdownNow();
    }
  }

  private Throwable confirmInTenantContext(
      UUID companyId, UUID saleId, CountDownLatch readyLatch, CountDownLatch startLatch)
      throws InterruptedException {
    readyLatch.countDown();
    startLatch.await();
    try {
      TenantContext.setCurrentCompanyId(companyId);
      saleService.confirmSale(saleId);
      return null;
    } catch (Throwable t) {
      return t;
    } finally {
      TenantContext.clear();
    }
  }

  private SaleResponse createDraftSale(
      String token, UUID customerId, UUID productId, int quantity) throws Exception {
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
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(productId, quantity)),
                                1,
                                LocalDate.of(2026, 8, 1),
                                null,
                                false))))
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
