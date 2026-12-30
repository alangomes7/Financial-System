package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentAllocationService;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

class SqlitePaymentAllocationIntegrationTest extends AbstractSqliteIntegrationTest {

  @Autowired private PaymentAllocationService paymentAllocationService;
  @MockitoSpyBean private PaymentAllocationRepository paymentAllocationRepository;

  private record TestEnv(String token, UUID companyId, UUID customerId, UUID productId) {}

  private TestEnv bootstrap() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Criadouro Alocacao",
                                "aloc@test.local",
                                "+5511999990000",
                                null,
                                "owner@aloc.local",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse auth =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);

    CustomerResponse cust =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCustomerRequest(
                                    "52998224725", "Cliente Aloc", null, "+5511988887777", null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CustomerResponse.class);

    ProductResponse prod =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest("Ave Aloc", 20, new BigDecimal("100.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    return new TestEnv(auth.accessToken(), auth.companyId(), cust.id(), prod.id());
  }

  private ReservationResponse createSale(TestEnv env, String total, int installments)
      throws Exception {
    CreateReservationRequest req =
        new CreateReservationRequest(
            env.customerId(),
            List.of(new CreateReservationItemRequest(env.productId(), 1)),
            Instant.now(),
            null,
            new BigDecimal(total),
            BigDecimal.ZERO,
            "Sale test",
            installments,
            LocalDate.of(2027, 1, 15),
            null,
            15,
            ReservationStatus.SALLE,
            null,
            null);
    return objectMapper.readValue(
        mockMvc
            .perform(
                post("/api/reservations/salles")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        ReservationResponse.class);
  }

  @Test
  void shouldSupportProgressiveRegressiveRedistributionOverpaymentRejectionAndRemovedCredits()
      throws Exception {
    TestEnv env = bootstrap();

    // 1. Removed credit endpoints must not exist
    mockMvc
        .perform(
            get("/api/reconciliation/customers/{id}", env.customerId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
        .andExpect(status().isNotFound());

    // 2. Legacy credit tables must be dropped
    Integer legacyTables =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('customer_credits', 'customer_credit_applications', 'customer_debits', 'payment_reconciliation_adjustments')",
            Integer.class);
    assertThat(legacyTables).isZero();

    // 3. Progressive allocation on R$ 400.00 (4 x R$ 100.00)
    ReservationResponse s1 = createSale(env, "400.00", 4);
    UUID s1i1 = s1.installments().get(0).id();

    // Exceeds current without strategy -> 400
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", s1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("250.00"), PaymentMethod.PIX, null, null, null, s1i1))))
        .andExpect(status().isBadRequest());

    // Exceeds total outstanding -> 409
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", s1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("400.01"),
                            PaymentMethod.PIX,
                            null,
                            null,
                            null,
                            s1i1,
                            PaymentAllocationStrategy.PROGRESSIVE,
                            null))))
        .andExpect(status().isConflict());

    // Valid progressive R$ 250.00
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", s1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("250.00"),
                            PaymentMethod.PIX,
                            null,
                            "PROG-1",
                            null,
                            s1i1,
                            PaymentAllocationStrategy.PROGRESSIVE,
                            null))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.allocationStrategy").value("PROGRESSIVE"))
        .andExpect(jsonPath("$.allocations.length()").value(3));

    ReservationResponse s1After =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", s1.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(s1After.paidAmount()).isEqualByComparingTo("250.00");
    assertThat(s1After.outstandingBalance()).isEqualByComparingTo("150.00");
    assertThat(s1After.installments().get(0).paidAmount()).isEqualByComparingTo("100.00");
    assertThat(s1After.installments().get(1).paidAmount()).isEqualByComparingTo("100.00");
    assertThat(s1After.installments().get(2).paidAmount()).isEqualByComparingTo("50.00");
    assertThat(s1After.installments().get(3).paidAmount()).isEqualByComparingTo("0.00");

    // 4. Regressive allocation on R$ 400.00 (4 x R$ 100.00)
    ReservationResponse s2 = createSale(env, "400.00", 4);
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", s2.installments().get(0).id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    String.format(
                        "{\"amount\":250.00,\"paymentMethod\":\"CASH\",\"allocationStrategy\":\"REGRESSIVE\"}")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.allocationStrategy").value("REGRESSIVE"))
        .andExpect(jsonPath("$.allocations.length()").value(3));

    ReservationResponse s2After =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", s2.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(s2After.installments().get(0).paidAmount()).isEqualByComparingTo("100.00");
    assertThat(s2After.installments().get(1).paidAmount()).isEqualByComparingTo("0.00");
    assertThat(s2After.installments().get(2).paidAmount()).isEqualByComparingTo("50.00");
    assertThat(s2After.installments().get(3).paidAmount()).isEqualByComparingTo("100.00");

    // 5. Partial payment with NEXT_INSTALLMENT redistribution preserves historical payment amount
    ReservationResponse s3 = createSale(env, "300.00", 3);
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", s3.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("40.00"),
                            PaymentMethod.DEBIT_CARD,
                            null,
                            "PART-1",
                            null,
                            s3.installments().get(0).id(),
                            null,
                            RemainingBalanceStrategy.NEXT_INSTALLMENT))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.amount").value(40.0))
        .andExpect(jsonPath("$.remainingBalanceStrategy").value("NEXT_INSTALLMENT"));

    ReservationResponse s3After =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", s3.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(s3After.payments().get(0).amount()).isEqualByComparingTo("40.00");
    assertThat(s3After.installments().get(0).amount()).isEqualByComparingTo("40.00");
    assertThat(s3After.installments().get(0).outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(s3After.installments().get(1).amount()).isEqualByComparingTo("160.00");
    assertThat(s3After.installments().get(2).amount()).isEqualByComparingTo("100.00");
    assertThat(s3After.paidAmount().add(s3After.outstandingBalance()))
        .isEqualByComparingTo(s3After.totalAmount());

    // 6. Cancel redistributed payment restores balances and preserves audit allocation row
    UUID partPaymentId = s3After.payments().get(0).id();
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments/{pid}/cancel", s3.id(), partPaymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    ReservationResponse s3Restored =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", s3.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(s3Restored.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(s3Restored.outstandingBalance()).isEqualByComparingTo("300.00");
    assertThat(s3Restored.installments().get(0).amount()).isEqualByComparingTo("100.00");
    assertThat(s3Restored.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(s3Restored.installments().get(2).amount()).isEqualByComparingTo("100.00");

    // 7. Partial payment with FINAL_INSTALLMENTS redistribution rounds exact cents in reverse order
    ReservationResponse s4 = createSale(env, "450.00", 3);
    // 3 equal installments of R$ 150.00; pay R$ 50.00 on installment #1 -> shortfall R$ 100.00 split over #3 (+50.00) and #2 (+50.00)
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", s4.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("50.00"),
                            PaymentMethod.PIX,
                            null,
                            "FINAL-1",
                            null,
                            s4.installments().get(0).id(),
                            null,
                            RemainingBalanceStrategy.FINAL_INSTALLMENTS))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.remainingBalanceStrategy").value("FINAL_INSTALLMENTS"));

    ReservationResponse s4After =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", s4.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(s4After.installments().get(0).amount()).isEqualByComparingTo("50.00");
    assertThat(s4After.installments().get(1).amount()).isEqualByComparingTo("200.00");
    assertThat(s4After.installments().get(2).amount()).isEqualByComparingTo("200.00");
    assertThat(s4After.paidAmount().add(s4After.outstandingBalance()))
        .isEqualByComparingTo(s4After.totalAmount());
  }

  @Test
  void shouldRollbackPaymentAndInstallmentsWhenAllocationPersistenceFails() throws Exception {
    TestEnv env = bootstrap();
    ReservationResponse sale = createSale(env, "300.00", 3);

    doThrow(new RuntimeException("Simulated allocation persistence failure"))
        .when(paymentAllocationRepository)
        .saveAllAndFlush(anyList());
    try {
      mockMvc
          .perform(
              post("/api/reservations/{id}/payments", sale.id())
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      objectMapper.writeValueAsString(
                          new CreateReservationPaymentRequest(
                              new BigDecimal("100.00"),
                              PaymentMethod.PIX,
                              null,
                              "RB-1",
                              null,
                              sale.installments().get(0).id()))))
          .andExpect(status().isInternalServerError());
    } finally {
      reset(paymentAllocationRepository);
    }

    ReservationResponse after =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", sale.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(after.payments()).isEmpty();
    assertThat(after.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(after.outstandingBalance()).isEqualByComparingTo("300.00");
    assertThat(after.installments().get(0).amount()).isEqualByComparingTo("100.00");
    assertThat(paymentAllocationRepository.findAllByCompanyIdAndReservationId(env.companyId(), sale.id()))
        .isEmpty();
  }

  @Test
  void shouldPreventConcurrentOverpaymentsAndKeepInvariant() throws Exception {
    TestEnv env = bootstrap();
    ReservationResponse sale = createSale(env, "300.00", 3);

    int threads = 5;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> futures = new ArrayList<>();

    for (int i = 0; i < threads; i++) {
      final int idx = i;
      Callable<Boolean> task =
          () -> {
            ready.countDown();
            start.await();
            try {
              paymentAllocationService.registerPayment(
                  env.companyId(),
                  sale.id(),
                  null,
                  new BigDecimal("100.00"),
                  PaymentMethod.PIX,
                  Instant.now(),
                  "CONC-" + idx,
                  null,
                  PaymentAllocationStrategy.PROGRESSIVE,
                  null);
              return true;
            } catch (ConflictException | ObjectOptimisticLockingFailureException ex) {
              return false;
            } catch (RuntimeException ex) {
              if (ex.getMessage() != null && ex.getMessage().contains("locked")) {
                return false;
              }
              throw ex;
            }
          };
      futures.add(pool.submit(task));
    }

    ready.await();
    start.countDown();

    int successes = 0;
    for (Future<Boolean> f : futures) {
      if (f.get()) {
        successes++;
      }
    }
    pool.shutdown();

    assertThat(successes).isLessThanOrEqualTo(3);

    ReservationResponse after =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", sale.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(after.paidAmount()).isLessThanOrEqualTo(new BigDecimal("300.00"));
    assertThat(after.paidAmount().add(after.outstandingBalance()))
        .isEqualByComparingTo(after.totalAmount());
    assertThat(paymentAllocationRepository.findAllByCompanyIdAndReservationId(env.companyId(), sale.id()))
        .hasSize(successes);
  }
}
