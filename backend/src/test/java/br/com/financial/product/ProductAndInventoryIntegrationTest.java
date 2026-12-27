package br.com.financial.product;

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
import br.com.financial.inventory.dto.CreateStockMovementRequest;
import br.com.financial.inventory.dto.StockValidationItemRequest;
import br.com.financial.inventory.dto.StockValidationRequest;
import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.dto.UpdateProductRequest;
import br.com.financial.product.entity.Product;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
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

class ProductAndInventoryIntegrationTest extends AbstractIntegrationTest {

  @Autowired private InventoryService inventoryService;

  @Test
  void shouldPerformProductCrudStockMovementsValidationAndTenantIsolation() throws Exception {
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

    // Negative quantity or negative price rejected with 400
    mockMvc
        .perform(
            post("/api/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateProductRequest("Bad Qty", -1, new BigDecimal("10.00")))))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateProductRequest("Bad Price", 5, new BigDecimal("-1.00")))))
        .andExpect(status().isBadRequest());

    // Create product with initial quantity > 0 -> creates initial ADJUSTMENT movement
    MvcResult createNotebook =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest("Notebook Pro", 10, new BigDecimal("3500.50")))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Notebook Pro"))
            .andExpect(jsonPath("$.quantity").value(10))
            .andExpect(jsonPath("$.price").value(3500.50))
            .andReturn();

    ProductResponse notebook =
        objectMapper.readValue(
            createNotebook.getResponse().getContentAsString(), ProductResponse.class);

    // Create product with quantity = 0 -> no initial movement
    MvcResult createMouse =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest("Wireless Mouse", 0, new BigDecimal("99.90")))))
            .andExpect(status().isCreated())
            .andReturn();
    ProductResponse mouse =
        objectMapper.readValue(
            createMouse.getResponse().getContentAsString(), ProductResponse.class);

    // Verify initial movement created only for Notebook Pro
    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", notebook.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].movementType").value("ADJUSTMENT"))
        .andExpect(jsonPath("$[0].previousQuantity").value(0))
        .andExpect(jsonPath("$[0].quantityChange").value(10))
        .andExpect(jsonPath("$[0].newQuantity").value(10));

    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", mouse.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    // Manual PURCHASE (+5) -> quantity becomes 15
    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.PURCHASE, 5, "Supplier restock"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.previousQuantity").value(10))
        .andExpect(jsonPath("$.quantityChange").value(5))
        .andExpect(jsonPath("$.newQuantity").value(15));

    // Manual ADJUSTMENT (-3) -> quantity becomes 12
    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.ADJUSTMENT, -3, "Damaged units"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.previousQuantity").value(15))
        .andExpect(jsonPath("$.quantityChange").value(-3))
        .andExpect(jsonPath("$.newQuantity").value(12));

    // Manual RETURN (+2) -> quantity becomes 14
    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.RETURN, 2, "Customer return"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.newQuantity").value(14));

    // Reject manual SALE / CANCELLATION (400), zero change (400), negative PURCHASE (400)
    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.SALE, -1, "Manual sale"))))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.ADJUSTMENT, 0, "Zero"))))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.PURCHASE, -2, "Wrong sign"))))
        .andExpect(status().isBadRequest());

    // Insufficient stock adjustment (-15 when available is 14) -> 409 Conflict and quantity unchanged
    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.ADJUSTMENT, -15, "Too much"))))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            get("/api/products/{id}", notebook.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(14));

    // Batch stock validation (aggregates duplicate lines for same product)
    mockMvc
        .perform(
            post("/api/inventory/validate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new StockValidationRequest(
                            List.of(
                                new StockValidationItemRequest(notebook.id(), 10),
                                new StockValidationItemRequest(notebook.id(), 5),
                                new StockValidationItemRequest(mouse.id(), 1))))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].productId").value(notebook.id().toString()))
        .andExpect(jsonPath("$[0].availableQuantity").value(14))
        .andExpect(jsonPath("$[0].requestedQuantity").value(15))
        .andExpect(jsonPath("$[0].sufficient").value(false))
        .andExpect(jsonPath("$[1].productId").value(mouse.id().toString()))
        .andExpect(jsonPath("$[1].sufficient").value(false));

    // Filter movements by movementType
    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", notebook.id().toString())
                .param("movementType", "PURCHASE")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].movementType").value("PURCHASE"));

    // Tenant isolation: Company B cannot access Company A products, movements, or validate them
    mockMvc
        .perform(
            get("/api/products/{id}", notebook.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", notebook.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/inventory/movements")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateStockMovementRequest(
                            notebook.id(), StockMovementType.PURCHASE, 1, "Cross-tenant"))))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/inventory/validate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new StockValidationRequest(
                            List.of(new StockValidationItemRequest(notebook.id(), 1))))))
        .andExpect(status().isNotFound());

    // Update product name and price without altering stock
    mockMvc
        .perform(
            put("/api/products/{id}", notebook.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateProductRequest("Notebook Pro Max", new BigDecimal("3999.00")))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Notebook Pro Max"))
        .andExpect(jsonPath("$.price").value(3999.00))
        .andExpect(jsonPath("$.quantity").value(14));

    // Search products by name
    mockMvc
        .perform(
            get("/api/products")
                .param("search", "max")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(notebook.id().toString()));

    // Soft-deactivate product (POST /api/products/{id}/deactivate) preserves DB record & historical movements
    mockMvc
        .perform(
            post("/api/products/{id}/deactivate", notebook.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false))
        .andExpect(jsonPath("$.deletedAt").isNotEmpty());

    // Hidden from default active product listing unless includeInactive=true
    mockMvc
        .perform(
            get("/api/products")
                .param("search", "max")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    mockMvc
        .perform(
            get("/api/products/{id}", notebook.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", notebook.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(4));

    // Tenant isolation preserved for deactivated product movements
    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", notebook.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    Product persisted = productRepository.findById(notebook.id()).orElseThrow();
    assertThat(persisted.getDeletedAt()).isNotNull();

    // Permanent delete (DELETE /api/products/{id}) of a product without reservation/sale history removes it completely -> 404
    mockMvc
        .perform(
            delete("/api/products/{id}", mouse.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/products/{id}", mouse.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            get("/api/inventory/movements")
                .param("productId", mouse.id().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isNotFound());

    assertThat(productRepository.findById(mouse.id())).isEmpty();
  }

  @Test
  void shouldPreventConcurrentOversellWithPessimisticLocking() throws Exception {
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

    MvcResult createResult =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest("Limited Item", 5, new BigDecimal("100.00")))))
            .andExpect(status().isCreated())
            .andReturn();

    ProductResponse product =
        objectMapper.readValue(
            createResult.getResponse().getContentAsString(), ProductResponse.class);

    CountDownLatch readyLatch = new CountDownLatch(2);
    CountDownLatch startLatch = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);

    try {
      Callable<Throwable> attemptDeduction =
          () -> {
            readyLatch.countDown();
            startLatch.await();
            try {
              inventoryService.deductStock(
                  companyId, product.id(), 4, null, "Concurrent sale test");
              return null;
            } catch (Throwable t) {
              return t;
            }
          };

      Future<Throwable> f1 = executor.submit(attemptDeduction);
      Future<Throwable> f2 = executor.submit(attemptDeduction);

      readyLatch.await();
      startLatch.countDown();

      List<Throwable> outcomes = new ArrayList<>();
      outcomes.add(f1.get());
      outcomes.add(f2.get());

      long successes = outcomes.stream().filter(t -> t == null).count();
      long insufficientFailures =
          outcomes.stream().filter(InsufficientStockException.class::isInstance).count();

      assertThat(successes).isEqualTo(1);
      assertThat(insufficientFailures).isEqualTo(1);

      Product updated = productRepository.findById(product.id()).orElseThrow();
      assertThat(updated.getQuantity()).isEqualTo(1);

      List<StockMovement> saleMovements =
          stockMovementRepository.findAllByCompanyIdAndProductIdAndMovementTypeOrderByCreatedAtDesc(
              companyId, product.id(), StockMovementType.SALE);
      assertThat(saleMovements).hasSize(1);
      assertThat(saleMovements.getFirst().getPreviousQuantity()).isEqualTo(5);
      assertThat(saleMovements.getFirst().getQuantityChange()).isEqualTo(-4);
      assertThat(saleMovements.getFirst().getNewQuantity()).isEqualTo(1);
    } finally {
      executor.shutdownNow();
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
