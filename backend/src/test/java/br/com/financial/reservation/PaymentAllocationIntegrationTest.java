package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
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
import br.com.financial.support.AbstractIntegrationTest;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

class PaymentAllocationIntegrationTest extends AbstractIntegrationTest {

  @Autowired private PaymentAllocationService paymentAllocationService;
  @MockitoSpyBean private PaymentAllocationRepository paymentAllocationRepository;

  private record TestEnv(String token, UUID companyId, UUID customerId, UUID productId) {}

  private TestEnv bootstrap() throws Exception {
    seedSystemAdmin("admin@alloc.com", "AdminPass123!", true);
    AuthTokenResponse adminAuth =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new LoginRequest("admin@alloc.com", "AdminPass123!"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            AuthTokenResponse.class);

    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            "11222333000181",
                            "Alloc Corp",
                            "alloc@corp.com",
                            null,
                            null,
                            "owner@alloc.com",
                            "CompanyPass123!"))))
        .andExpect(status().isCreated());

    AuthTokenResponse companyAuth =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new LoginRequest("owner@alloc.com", "CompanyPass123!"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            AuthTokenResponse.class);

    CustomerResponse customer =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyAuth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateCustomerRequest(
                                    "52998224725", "Cliente PG", null, "+5511999990000", null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            CustomerResponse.class);

    ProductResponse product =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyAuth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateProductRequest("Produto PG", 20, new BigDecimal("100.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    return new TestEnv(
        companyAuth.accessToken(), companyAuth.companyId(), customer.id(), product.id());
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
            "PG allocation test",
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
  void shouldPersistProgressiveRegressiveRedistributionAndRollbackOnFailure() throws Exception {
    TestEnv env = bootstrap();
    ReservationResponse sale = createSale(env, "400.00", 4);

    // Progressive allocation via REST
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", sale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("250.00"),
                            PaymentMethod.PIX,
                            null,
                            "PG-PROG",
                            null,
                            sale.installments().get(0).id(),
                            PaymentAllocationStrategy.PROGRESSIVE,
                            null))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.allocations.length()").value(3));

    // Overpayment rejected with 409 Conflict
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", sale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("150.01"),
                            PaymentMethod.PIX,
                            null,
                            "PG-OVER",
                            null,
                            null,
                            PaymentAllocationStrategy.REGRESSIVE,
                            null))))
        .andExpect(status().isConflict());

    // Final-installments partial redistribution on second sale
    ReservationResponse sale2 = createSale(env, "450.00", 4);
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", sale2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("12.50"),
                            PaymentMethod.CASH,
                            null,
                            "PG-PART",
                            null,
                            sale2.installments().get(0).id(),
                            null,
                            RemainingBalanceStrategy.FINAL_INSTALLMENTS))))
        .andExpect(status().isCreated());

    ReservationResponse sale2After =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", sale2.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(sale2After.paidAmount().add(sale2After.outstandingBalance()))
        .isEqualByComparingTo("450.00");
    assertThat(sale2After.installments().get(0).amount()).isEqualByComparingTo("12.50");
    assertThat(sale2After.installments().get(0).outstandingBalance()).isEqualByComparingTo("0.00");

    // Simulate failure during allocation persistence -> entire transaction rolls back
    ReservationResponse sale3 = createSale(env, "300.00", 3);
    doThrow(new RuntimeException("Simulated allocation failure"))
        .when(paymentAllocationRepository)
        .saveAllAndFlush(anyList());
    try {
      mockMvc
          .perform(
              post("/api/reservations/{id}/payments", sale3.id())
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      objectMapper.writeValueAsString(
                          new CreateReservationPaymentRequest(
                              new BigDecimal("100.00"),
                              PaymentMethod.PIX,
                              null,
                              "ROLLBACK",
                              null,
                              sale3.installments().get(0).id()))))
          .andExpect(status().isInternalServerError());
    } finally {
      reset(paymentAllocationRepository);
    }

    ReservationResponse sale3After =
        objectMapper.readValue(
            mockMvc
                .perform(
                    get("/api/reservations/{id}", sale3.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(sale3After.payments()).isEmpty();
    assertThat(sale3After.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(sale3After.outstandingBalance()).isEqualByComparingTo("300.00");
  }

  @Test
  void shouldPreventConcurrentOverpaymentsWithPostgresPessimisticLocking() throws Exception {
    TestEnv env = bootstrap();
    ReservationResponse sale = createSale(env, "300.00", 3);

    int threads = 5;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> results = new ArrayList<>();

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
                  "PG-CONC-" + idx,
                  null,
                  PaymentAllocationStrategy.PROGRESSIVE,
                  null);
              return true;
            } catch (ConflictException ex) {
              return false;
            }
          };
      results.add(pool.submit(task));
    }

    ready.await();
    start.countDown();

    int successes = 0;
    for (Future<Boolean> f : results) {
      if (f.get()) {
        successes++;
      }
    }
    pool.shutdown();

    assertThat(successes).isEqualTo(3);

    MvcResult check =
        mockMvc
            .perform(
                get("/api/reservations/{id}", sale.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
            .andExpect(status().isOk())
            .andReturn();
    ReservationResponse after =
        objectMapper.readValue(check.getResponse().getContentAsString(), ReservationResponse.class);
    assertThat(after.paidAmount()).isEqualByComparingTo("300.00");
    assertThat(after.outstandingBalance()).isEqualByComparingTo("0.00");
  }
}
