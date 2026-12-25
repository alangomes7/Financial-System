package br.com.financial.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.inventory.config.InventoryRetentionProperties;
import br.com.financial.inventory.dto.CreateStockMovementRequest;
import br.com.financial.inventory.dto.StockMovementResponse;
import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.inventory.service.StockMovementRetentionCleanupService;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.entity.Product;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
import br.com.financial.support.AbstractIntegrationTest;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class StockMovementRetentionIntegrationTest extends AbstractIntegrationTest {

  @Autowired private StockMovementRetentionCleanupService retentionCleanupService;
  @Autowired private InventoryRetentionProperties retentionProperties;
  @Autowired private Clock clock;

  @Test
  void shouldEnforceCleanupEligibilityPreserveStockAndSaleReportsAndRestrictStockReportsTo24Months()
      throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    String adminToken = login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    UUID companyId =
        createCompany(
            adminToken,
            "11222333000181",
            "Retention Aviario Ltda",
            "retention@company.com",
            "retention@login.com");
    String token = login("/api/auth/login", "retention@login.com", "CompanyPass123!");

    // Configure company timezone explicitly
    ZoneId companyZone = ZoneId.of("America/Sao_Paulo");
    mockMvc
        .perform(
            put("/api/settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanySettingsRequest(companyZone.getId()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.timezone").value("America/Sao_Paulo"));

    CustomerResponse customer = createCustomer(token, "52998224725", "Mariana Retention");

    // Create product with 100 initial units
    ProductResponse product =
        createProduct(token, "Arara Caninde", 100, new BigDecimal("1000.00"));
    UUID initialStockMovementId = findSingleMovementForReservation(companyId, null).getId();

    ZonedDateTime nowZoned = ZonedDateTime.ofInstant(Instant.now(clock), companyZone);
    Instant sevenMonthsAgo = nowZoned.minusMonths(7).toInstant();
    Instant eightMonthsAgo = nowZoned.minusMonths(8).toInstant();
    Instant threeMonthsAgo = nowZoned.minusMonths(3).toInstant();
    Instant twentyThreeMonthsAgo = nowZoned.minusMonths(23).toInstant();
    Instant twentyFiveMonthsAgo = nowZoned.minusMonths(25).toInstant();

    // Age initial stock movement to 1 month ago so it stays inside 24m report window
    backdateMovement(initialStockMovementId, nowZoned.minusMonths(1).toInstant());

    // Case 1a: Movement older than 6 months + fully paid Direct Salle -> MUST BE DELETED
    ReservationResponse oldPaidSalle =
        createDirectSalle(
            token, customer.id(), product.id(), 2, new BigDecimal("2000.00"), sevenMonthsAgo);
    payReservation(token, oldPaidSalle.id(), new BigDecimal("2000.00"), sevenMonthsAgo);
    UUID movOldPaidSalle = findSingleMovementForReservation(companyId, oldPaidSalle.id()).getId();
    backdateMovement(movOldPaidSalle, sevenMonthsAgo);

    // Case 1b: Movement older than 6 months + fully paid Reservation (CONFIRMED) -> MUST BE DELETED
    ReservationResponse oldPaidReservation =
        createReservation(
            token, customer.id(), product.id(), 3, new BigDecimal("3000.00"), eightMonthsAgo);
    payReservation(token, oldPaidReservation.id(), new BigDecimal("1500.00"), eightMonthsAgo);
    payReservation(token, oldPaidReservation.id(), new BigDecimal("1500.00"), sevenMonthsAgo);
    UUID movOldPaidReservation =
        findSingleMovementForReservation(companyId, oldPaidReservation.id()).getId();
    backdateMovement(movOldPaidReservation, eightMonthsAgo);

    // Case 2: Movement newer than 6 months + fully paid transaction -> MUST BE PRESERVED
    ReservationResponse recentPaidSalle =
        createDirectSalle(
            token, customer.id(), product.id(), 1, new BigDecimal("1000.00"), threeMonthsAgo);
    payReservation(token, recentPaidSalle.id(), new BigDecimal("1000.00"), threeMonthsAgo);
    UUID movRecentPaidSalle =
        findSingleMovementForReservation(companyId, recentPaidSalle.id()).getId();
    backdateMovement(movRecentPaidSalle, threeMonthsAgo);

    // Case 3: Movement older than 6 months + partially paid transaction -> MUST BE PRESERVED
    ReservationResponse oldPartiallyPaidSalle =
        createDirectSalle(
            token, customer.id(), product.id(), 2, new BigDecimal("2000.00"), sevenMonthsAgo);
    payReservation(token, oldPartiallyPaidSalle.id(), new BigDecimal("800.00"), sevenMonthsAgo);
    UUID movOldPartial =
        findSingleMovementForReservation(companyId, oldPartiallyPaidSalle.id()).getId();
    backdateMovement(movOldPartial, sevenMonthsAgo);

    // Case 4a: Movement older than 6 months + unpaid transaction -> MUST BE PRESERVED
    ReservationResponse oldUnpaidReservation =
        createReservation(
            token, customer.id(), product.id(), 1, new BigDecimal("1000.00"), eightMonthsAgo);
    UUID movOldUnpaid =
        findSingleMovementForReservation(companyId, oldUnpaidReservation.id()).getId();
    backdateMovement(movOldUnpaid, eightMonthsAgo);

    // Case 4b: Movement older than 6 months + transaction with only REFUNDED/CANCELLED payments ->
    // MUST BE PRESERVED (outstanding balance > 0)
    ReservationResponse oldRefundedSalle =
        createDirectSalle(
            token, customer.id(), product.id(), 1, new BigDecimal("1000.00"), sevenMonthsAgo);
    UUID refundedPaymentId =
        payReservation(token, oldRefundedSalle.id(), new BigDecimal("1000.00"), sevenMonthsAgo);
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments/{pid}/refund", oldRefundedSalle.id(), refundedPaymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());
    UUID movOldRefunded =
        findSingleMovementForReservation(companyId, oldRefundedSalle.id()).getId();
    backdateMovement(movOldRefunded, sevenMonthsAgo);

    // Case 4c: Movement older than 6 months + CANCELLED transaction -> MUST BE PRESERVED
    ReservationResponse oldCancelledReservation =
        createReservation(
            token, customer.id(), product.id(), 2, new BigDecimal("2000.00"), eightMonthsAgo);
    mockMvc
        .perform(
            post("/api/reservations/{id}/cancel", oldCancelledReservation.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());
    List<StockMovement> cancelledMovs =
        stockMovementRepository.findAllByCompanyIdOrderByCreatedAtDesc(companyId).stream()
            .filter(m -> oldCancelledReservation.id().equals(m.getReservationId()))
            .toList();
    assertThat(cancelledMovs).hasSize(2); // allocation SALE + release CANCELLATION
    for (StockMovement m : cancelledMovs) {
      backdateMovement(m.getId(), eightMonthsAgo);
    }

    // Case 5a: Movement older than 6 months (7m) + NO associated transaction -> MUST BE PRESERVED
    UUID movManualSevenMonths =
        recordManualMovement(token, product.id(), StockMovementType.PURCHASE, 5, "Restock 7m");
    backdateMovement(movManualSevenMonths, sevenMonthsAgo);

    // Case 5b / 8a: Movement 23 months old (within 24m) + NO associated transaction -> PRESERVED &
    // VISIBLE IN REPORT
    UUID movManual23Months =
        recordManualMovement(token, product.id(), StockMovementType.RETURN, 2, "Return 23m");
    backdateMovement(movManual23Months, twentyThreeMonthsAgo);

    // Case 5c / 8b: Movement 25 months old (older than 24m) + NO associated transaction ->
    // PRESERVED BY 6M CLEANUP, EXCLUDED FROM 24M STOCK MOVEMENT REPORT
    UUID movManual25Months =
        recordManualMovement(token, product.id(), StockMovementType.ADJUSTMENT, 3, "Adjust 25m");
    backdateMovement(movManual25Months, twentyFiveMonthsAgo);

    // Capture exact product quantity BEFORE cleanup:
    // 100 - 2 - 3 - 1 - 2 - 1 - 1 - 2 + 2 + 5 + 2 + 3 = 100
    Product productBefore = productRepository.findById(product.id()).orElseThrow();
    int expectedStockQuantity = productBefore.getQuantity();
    assertThat(expectedStockQuantity).isEqualTo(100);

    long reservationCountBefore = reservationRepository.count();
    long itemCountBefore = reservationItemRepository.count();
    long paymentCountBefore = reservationPaymentRepository.count();
    long productCountBefore = productRepository.count();

    // Case 9: Run scheduled cleanup entrypoint (temporarily enabling scheduled toggle)
    boolean previousEnabled = retentionProperties.isCleanupEnabled();
    retentionProperties.setCleanupEnabled(true);
    try {
      retentionCleanupService.scheduledCleanup();
    } finally {
      retentionProperties.setCleanupEnabled(previousEnabled);
    }

    // Verify idempotency: running cleanup a second time deletes 0 records and changes nothing
    int secondRunDeleted = retentionCleanupService.cleanupAllCompanies();
    assertThat(secondRunDeleted).isZero();

    // Verify ONLY the 2 eligible movements (movOldPaidSalle & movOldPaidReservation) were deleted
    assertThat(stockMovementRepository.findById(movOldPaidSalle)).isEmpty();
    assertThat(stockMovementRepository.findById(movOldPaidReservation)).isEmpty();

    // Verify all non-eligible movements remain in database
    assertThat(stockMovementRepository.findById(initialStockMovementId)).isPresent();
    assertThat(stockMovementRepository.findById(movRecentPaidSalle)).isPresent();
    assertThat(stockMovementRepository.findById(movOldPartial)).isPresent();
    assertThat(stockMovementRepository.findById(movOldUnpaid)).isPresent();
    assertThat(stockMovementRepository.findById(movOldRefunded)).isPresent();
    for (StockMovement m : cancelledMovs) {
      assertThat(stockMovementRepository.findById(m.getId())).isPresent();
    }
    assertThat(stockMovementRepository.findById(movManualSevenMonths)).isPresent();
    assertThat(stockMovementRepository.findById(movManual23Months)).isPresent();
    assertThat(stockMovementRepository.findById(movManual25Months)).isPresent();

    // Case 6: Stock quantity & related business tables remain completely unchanged
    Product productAfter = productRepository.findById(product.id()).orElseThrow();
    assertThat(productAfter.getQuantity()).isEqualTo(expectedStockQuantity);
    assertThat(reservationRepository.count()).isEqualTo(reservationCountBefore);
    assertThat(reservationItemRepository.count()).isEqualTo(itemCountBefore);
    assertThat(reservationPaymentRepository.count()).isEqualTo(paymentCountBefore);
    assertThat(productRepository.count()).isEqualTo(productCountBefore);

    mockMvc
        .perform(
            get("/api/dashboard/inventory-report")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalUnitsInStock").value(expectedStockQuantity))
        .andExpect(jsonPath("$.products[0].quantity").value(expectedStockQuantity));

    // Case 7: Sale and reservation detail APIs, summaries, customer history, and PDF reports remain
    // complete after their stock movement records were deleted
    mockMvc
        .perform(
            get("/api/reservations/{id}", oldPaidSalle.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.totalAmount").value(2000.00))
        .andExpect(jsonPath("$.paidAmount").value(2000.00))
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0].productName").value("Arara Caninde"))
        .andExpect(jsonPath("$.items[0].quantity").value(2))
        .andExpect(jsonPath("$.payments.length()").value(1));

    mockMvc
        .perform(
            get("/api/reservations/{id}", oldPaidReservation.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("PAID"))
        .andExpect(jsonPath("$.totalAmount").value(3000.00))
        .andExpect(jsonPath("$.paidAmount").value(3000.00))
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0].productName").value("Arara Caninde"))
        .andExpect(jsonPath("$.items[0].quantity").value(3))
        .andExpect(jsonPath("$.payments.length()").value(2));

    MvcResult sallePdfRes =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", oldPaidSalle.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    String sallePdfText = extractPdfText(sallePdfRes.getResponse().getContentAsByteArray());
    assertThat(sallePdfText)
        .contains("Comprovante de Venda")
        .contains("Arara Caninde")
        .contains("R$ 2.000,00");

    MvcResult reservationPdfRes =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", oldPaidReservation.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    String reservationPdfText =
        extractPdfText(reservationPdfRes.getResponse().getContentAsByteArray());
    assertThat(reservationPdfText)
        .contains("Comprovante de Reserva")
        .contains("Arara Caninde")
        .contains("R$ 3.000,00");

    mockMvc
        .perform(
            get("/api/customers/{id}/financial-history", customer.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sales.length()").value(7));

    // Case 8: Stock movement reports (/api/inventory/movements) across all filter combinations
    // strictly restrict results to the last 24 months (include 23m, exclude 25m and cleaned 7m/8m)
    Set<UUID> allReportedIds =
        fetchMovements(token, null, null).stream()
            .map(StockMovementResponse::id)
            .collect(Collectors.toSet());
    assertThat(allReportedIds)
        .contains(
            initialStockMovementId,
            movRecentPaidSalle,
            movOldPartial,
            movOldUnpaid,
            movOldRefunded,
            movManualSevenMonths,
            movManual23Months)
        .doesNotContain(movManual25Months, movOldPaidSalle, movOldPaidReservation);

    Set<UUID> byProductIds =
        fetchMovements(token, product.id(), null).stream()
            .map(StockMovementResponse::id)
            .collect(Collectors.toSet());
    assertThat(byProductIds)
        .contains(movManual23Months)
        .doesNotContain(movManual25Months, movOldPaidSalle, movOldPaidReservation);

    Set<UUID> byTypeAdjustmentIds =
        fetchMovements(token, null, StockMovementType.ADJUSTMENT).stream()
            .map(StockMovementResponse::id)
            .collect(Collectors.toSet());
    assertThat(byTypeAdjustmentIds)
        .contains(initialStockMovementId)
        .doesNotContain(movManual25Months);

    Set<UUID> byProductAndTypeAdjustmentIds =
        fetchMovements(token, product.id(), StockMovementType.ADJUSTMENT).stream()
            .map(StockMovementResponse::id)
            .collect(Collectors.toSet());
    assertThat(byProductAndTypeAdjustmentIds)
        .contains(initialStockMovementId)
        .doesNotContain(movManual25Months);
  }

  private void backdateMovement(UUID movementId, Instant createdAt) {
    jdbcTemplate.update(
        "UPDATE stock_movements SET created_at = ? WHERE id = ?",
        Timestamp.from(createdAt),
        movementId);
  }

  private StockMovement findSingleMovementForReservation(UUID companyId, UUID reservationId) {
    List<StockMovement> matches =
        stockMovementRepository.findAllByCompanyIdOrderByCreatedAtDesc(companyId).stream()
            .filter(
                m ->
                    reservationId == null
                        ? m.getReservationId() == null
                        : reservationId.equals(m.getReservationId()))
            .toList();
    assertThat(matches).hasSize(1);
    return matches.getFirst();
  }

  private List<StockMovementResponse> fetchMovements(
      String token, UUID productId, StockMovementType type) throws Exception {
    var req = get("/api/inventory/movements").header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    if (productId != null) {
      req = req.param("productId", productId.toString());
    }
    if (type != null) {
      req = req.param("movementType", type.name());
    }
    MvcResult res = mockMvc.perform(req).andExpect(status().isOk()).andReturn();
    return Arrays.asList(
        objectMapper.readValue(
            res.getResponse().getContentAsString(), StockMovementResponse[].class));
  }

  private UUID recordManualMovement(
      String token, UUID productId, StockMovementType type, int qtyChange, String reason)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/inventory/movements")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateStockMovementRequest(productId, type, qtyChange, reason))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
            res.getResponse().getContentAsString(), StockMovementResponse.class)
        .id();
  }

  private ReservationResponse createReservation(
      String token,
      UUID customerId,
      UUID productId,
      int qty,
      BigDecimal total,
      Instant reservationDate)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customerId,
                                List.of(new CreateReservationItemRequest(productId, qty)),
                                reservationDate,
                                LocalDate.now().plusDays(15),
                                total,
                                "Reservation test"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private ReservationResponse createDirectSalle(
      String token,
      UUID customerId,
      UUID productId,
      int qty,
      BigDecimal total,
      Instant saleDate)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations/salles")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customerId,
                                List.of(new CreateReservationItemRequest(productId, qty)),
                                saleDate,
                                null,
                                total,
                                "Direct salle test"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private UUID payReservation(
      String token, UUID reservationId, BigDecimal amount, Instant paymentDate) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations/{id}/payments", reservationId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                amount,
                                PaymentMethod.PIX,
                                paymentDate,
                                "PIX-REF",
                                null,
                                null,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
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
                            new CreateCustomerRequest(cpf, name, null, "11999998888", null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(
      String token, String name, int quantity, BigDecimal price) throws Exception {
    MvcResult res =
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
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private String login(String endpoint, String email, String password) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper
        .readValue(result.getResponse().getContentAsString(), AuthTokenResponse.class)
        .accessToken();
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

  private static String extractPdfText(byte[] bytes) throws Exception {
    try (PdfReader reader = new PdfReader(bytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int i = 1; i <= reader.getNumberOfPages(); i++) {
        sb.append(extractor.getTextFromPage(i)).append('\n');
      }
      return sb.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }
  }
}
