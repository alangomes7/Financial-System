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
import br.com.financial.inventory.dto.CreateStockMovementRequest;
import br.com.financial.inventory.dto.StockMovementResponse;
import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.inventory.service.StockMovementRetentionCleanupService;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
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

class SqliteStockMovementRetentionIntegrationTest extends AbstractSqliteIntegrationTest {

  @Autowired private StockMovementRetentionCleanupService retentionCleanupService;
  @Autowired private Clock clock;

  @Test
  void shouldCleanUpEligibleMovementsAndEnforce24MonthReportWindowOnSqlite() throws Exception {
    MvcResult initRes =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "SQLite Retention Store",
                                "sqlite-ret@store.test",
                                null,
                                null,
                                "owner@sqlite-ret.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse auth =
        objectMapper.readValue(initRes.getResponse().getContentAsString(), AuthTokenResponse.class);
    String token = auth.accessToken();
    UUID companyId = auth.companyId();

    MvcResult custRes =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                "52998224725", "Cliente SQLite", null, null, null))))
            .andExpect(status().isCreated())
            .andReturn();
    CustomerResponse customer =
        objectMapper.readValue(custRes.getResponse().getContentAsString(), CustomerResponse.class);

    MvcResult prodRes =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateProductRequest("Papagaio", 20, new BigDecimal("500.00")))))
            .andExpect(status().isCreated())
            .andReturn();
    ProductResponse product =
        objectMapper.readValue(prodRes.getResponse().getContentAsString(), ProductResponse.class);

    ZonedDateTime nowZoned =
        ZonedDateTime.ofInstant(Instant.now(clock), ZoneId.of("America/Sao_Paulo"));
    Instant sevenMonthsAgo = nowZoned.minusMonths(7).toInstant();
    Instant twoMonthsAgo = nowZoned.minusMonths(2).toInstant();
    Instant twentyFiveMonthsAgo = nowZoned.minusMonths(25).toInstant();

    // Old fully paid sale -> deleted
    ReservationResponse oldPaid =
        createSalle(token, customer.id(), product.id(), 2, new BigDecimal("1000.00"), sevenMonthsAgo);
    pay(token, oldPaid.id(), new BigDecimal("1000.00"), sevenMonthsAgo);
    UUID movOldPaid = findMovementForReservation(companyId, oldPaid.id());
    backdateSqlite(movOldPaid, sevenMonthsAgo);

    // Recent fully paid sale -> preserved
    ReservationResponse recentPaid =
        createSalle(token, customer.id(), product.id(), 1, new BigDecimal("500.00"), twoMonthsAgo);
    pay(token, recentPaid.id(), new BigDecimal("500.00"), twoMonthsAgo);
    UUID movRecentPaid = findMovementForReservation(companyId, recentPaid.id());
    backdateSqlite(movRecentPaid, twoMonthsAgo);

    // Old partially paid sale -> preserved
    ReservationResponse oldPartial =
        createSalle(token, customer.id(), product.id(), 2, new BigDecimal("1000.00"), sevenMonthsAgo);
    pay(token, oldPartial.id(), new BigDecimal("300.00"), sevenMonthsAgo);
    UUID movOldPartial = findMovementForReservation(companyId, oldPartial.id());
    backdateSqlite(movOldPartial, sevenMonthsAgo);

    // 25-month-old manual movement -> preserved in DB, hidden from 24-month stock report
    MvcResult manual25Res =
        mockMvc
            .perform(
                post("/api/inventory/movements")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateStockMovementRequest(
                                product.id(), StockMovementType.PURCHASE, 5, "Old restock"))))
            .andExpect(status().isCreated())
            .andReturn();
    UUID movManual25 =
        objectMapper
            .readValue(manual25Res.getResponse().getContentAsString(), StockMovementResponse.class)
            .id();
    backdateSqlite(movManual25, twentyFiveMonthsAgo);

    int expectedStock = productRepository.findById(product.id()).orElseThrow().getQuantity();
    assertThat(expectedStock).isEqualTo(20); // 20 - 2 - 1 - 2 + 5 = 20

    int deleted = retentionCleanupService.cleanupAllCompanies();
    assertThat(deleted).isEqualTo(1);

    assertThat(stockMovementRepository.findById(movOldPaid)).isEmpty();
    assertThat(stockMovementRepository.findById(movRecentPaid)).isPresent();
    assertThat(stockMovementRepository.findById(movOldPartial)).isPresent();
    assertThat(stockMovementRepository.findById(movManual25)).isPresent();

    // Product stock unchanged
    assertThat(productRepository.findById(product.id()).orElseThrow().getQuantity())
        .isEqualTo(expectedStock);

    // Sale report remains intact
    mockMvc
        .perform(
            get("/api/reservations/{id}", oldPaid.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].productName").value("Papagaio"))
        .andExpect(jsonPath("$.items[0].quantity").value(2));

    // 24-month movement report excludes 25-month-old record
    MvcResult movListRes =
        mockMvc
            .perform(
                get("/api/inventory/movements")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    Set<UUID> reportedIds =
        Arrays.stream(
                objectMapper.readValue(
                    movListRes.getResponse().getContentAsString(), StockMovementResponse[].class))
            .map(StockMovementResponse::id)
            .collect(Collectors.toSet());
    assertThat(reportedIds)
        .contains(movRecentPaid, movOldPartial)
        .doesNotContain(movManual25, movOldPaid);
  }

  private void backdateSqlite(UUID movementId, Instant instant) {
    jdbcTemplate.update(
        "UPDATE stock_movements SET created_at = ? WHERE id = ?",
        instant.toEpochMilli(),
        movementId.toString());
  }

  private UUID findMovementForReservation(UUID companyId, UUID reservationId) {
    List<StockMovement> list =
        stockMovementRepository.findAllByCompanyIdOrderByCreatedAtDesc(companyId).stream()
            .filter(m -> reservationId.equals(m.getReservationId()))
            .toList();
    assertThat(list).hasSize(1);
    return list.getFirst().getId();
  }

  private ReservationResponse createSalle(
      String token, UUID customerId, UUID productId, int qty, BigDecimal total, Instant date)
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
                                date,
                                LocalDate.now().plusDays(7),
                                total,
                                "SQLite salle"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private void pay(String token, UUID reservationId, BigDecimal amount, Instant date)
      throws Exception {
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", reservationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            amount, PaymentMethod.PIX, date, "PIX", null, null, false))))
        .andExpect(status().isCreated());
  }
}
