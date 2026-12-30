package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.payment.service.PaymentAllocationService;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentInputRequest;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationInstallmentScheduleRequest;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.security.AuthenticatedPrincipal;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

class InstallmentReconfigurationIntegrationTest extends AbstractIntegrationTest {

  @Autowired private ReservationService reservationService;
  @Autowired private PaymentAllocationService paymentAllocationService;
  @MockitoSpyBean private ReservationInstallmentRepository spyInstallmentRepository;

  private record TestEnv(String token, UUID companyId, UUID accountId, String email, UUID customerId, UUID productId) {}

  private TestEnv bootstrap(String tag) throws Exception {
    String adminEmail = "admin-" + tag + "@reconfig.test";
    seedSystemAdmin(adminEmail, "AdminPass123!", true);
    AuthTokenResponse adminTokens = login("/api/admin/auth/login", adminEmail, "AdminPass123!");
    String companyEmail = "co-" + tag + "@reconfig.test";
    String accountEmail = "owner-" + tag + "@reconfig.test";
    MvcResult compResult =
        mockMvc
            .perform(
                post("/api/admin/companies")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCompanyRequest(
                                "11222333000181",
                                "Aviario Reconfig",
                                companyEmail,
                                null,
                                null,
                                accountEmail,
                                "CompanyPass123!"))))
            .andExpect(status().isCreated())
            .andReturn();
    UUID companyId =
        UUID.fromString(
            objectMapper.readTree(compResult.getResponse().getContentAsString()).get("id").asText());
    AuthTokenResponse auth = login("/api/auth/login", accountEmail, "CompanyPass123!");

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
                                    "52998224725", "Cliente Reconfig", null, "+5511999991111", null))))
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
                                new CreateProductRequest("Ave Reconfig", 50, new BigDecimal("300.00")))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ProductResponse.class);

    return new TestEnv(auth.accessToken(), companyId, auth.accountId(), accountEmail, cust.id(), prod.id());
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
            "Sale",
            installments,
            LocalDate.of(2027, 1, 15),
            null,
            15,
            ReservationStatus.SALLE);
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

  @Test
  void shouldPreserveFullyAndPartiallyPaidInstallmentsAndPaymentsAcrossRestApi() throws Exception {
    TestEnv env = bootstrap("main");

    // 1. All unpaid reconfiguration
    ReservationResponse sUnpaid = createSale(env, "900.00", 3);
    ReservationResponse sUnpaidReconf =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}/installments/schedule", sUnpaid.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationInstallmentScheduleRequest(
                                    InstallmentConfigurationMode.EQUAL,
                                    2,
                                    LocalDate.of(2027, 2, 10),
                                    null,
                                    10,
                                    null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);
    assertThat(sUnpaidReconf.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(new BigDecimal("450.00"), new BigDecimal("450.00"));

    // 2. Partially paid example: original R$ 300.00, paid R$ 100.00, redistribute R$ 200.00
    ReservationResponse sPart = createSale(env, "300.00", 1);
    UUID p1Id = sPart.installments().get(0).id();
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", sPart.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("100.00"),
                            PaymentMethod.PIX,
                            Instant.parse("2027-01-12T10:00:00Z"),
                            "PIX-100",
                            "Parcial",
                            p1Id,
                            null,
                            RemainingBalanceStrategy.KEEP_ON_INSTALLMENT))))
        .andExpect(status().isCreated());

    ReservationResponse sPartReconf =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}/installments/schedule", sPart.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationInstallmentScheduleRequest(
                                    InstallmentConfigurationMode.EQUAL,
                                    2,
                                    LocalDate.of(2027, 2, 15),
                                    null,
                                    15,
                                    null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(sPartReconf.installments()).hasSize(3);
    assertThat(sPartReconf.installments().get(0).id()).isEqualTo(p1Id);
    assertThat(sPartReconf.installments().get(0).originalAmount()).isEqualByComparingTo("300.00");
    assertThat(sPartReconf.installments().get(0).amount()).isEqualByComparingTo("100.00");
    assertThat(sPartReconf.installments().get(0).paidAmount()).isEqualByComparingTo("100.00");
    assertThat(sPartReconf.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(sPartReconf.installments().get(2).amount()).isEqualByComparingTo("100.00");
    assertThat(sPartReconf.payments()).hasSize(1);
    assertThat(sPartReconf.paidAmount()).isEqualByComparingTo("100.00");
    assertThat(sPartReconf.outstandingBalance()).isEqualByComparingTo("200.00");

    // 3. Reconfigure after FINAL_INSTALLMENTS partial payment (cleans obsolete adjustments cleanly)
    ReservationResponse sMix = createSale(env, "900.00", 3);
    UUID m1 = sMix.installments().get(0).id();
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", sMix.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateReservationPaymentRequest(
                            new BigDecimal("100.00"),
                            PaymentMethod.CASH,
                            Instant.now(),
                            "CASH-1",
                            null,
                            m1,
                            null,
                            RemainingBalanceStrategy.FINAL_INSTALLMENTS))))
        .andExpect(status().isCreated());

    // Passing paid installment ID must return 409 Conflict
    mockMvc
        .perform(
            put("/api/reservations/{id}/installments/schedule", sMix.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateReservationInstallmentScheduleRequest(
                            InstallmentConfigurationMode.CUSTOM,
                            1,
                            LocalDate.of(2027, 2, 15),
                            null,
                            15,
                            List.of(
                                new ReservationInstallmentInputRequest(
                                    m1,
                                    new BigDecimal("800.00"),
                                    true,
                                    LocalDate.of(2027, 2, 15),
                                    null))))))
        .andExpect(status().isConflict());

    ReservationResponse sMixReconf =
        objectMapper.readValue(
            mockMvc
                .perform(
                    put("/api/reservations/{id}/installments/schedule", sMix.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new UpdateReservationInstallmentScheduleRequest(
                                    InstallmentConfigurationMode.EQUAL,
                                    1,
                                    LocalDate.of(2027, 4, 10),
                                    null,
                                    10,
                                    null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    assertThat(sMixReconf.installments()).hasSize(2);
    assertThat(sMixReconf.installments().get(0).id()).isEqualTo(m1);
    assertThat(sMixReconf.installments().get(0).amount()).isEqualByComparingTo("100.00");
    assertThat(sMixReconf.installments().get(0).status().name()).isEqualTo("PAID");
    assertThat(sMixReconf.installments().get(1).amount()).isEqualByComparingTo("800.00");
    assertThat(sMixReconf.paidAmount()).isEqualByComparingTo("100.00");
    assertThat(sMixReconf.outstandingBalance()).isEqualByComparingTo("800.00");

    // Verify /api/installments/upcoming and /api/reservations/{id}/pdf remain healthy
    mockMvc
        .perform(
            get("/api/installments/upcoming")
                .param("customerId", env.customerId().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
        .andExpect(status().isOk());
    mockMvc
        .perform(
            get("/api/reservations/{id}/pdf", sMix.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token()))
        .andExpect(status().isOk());
  }

  @Test
  void shouldRollbackAllChangesWhenSchedulePersistenceFails() throws Exception {
    TestEnv env = bootstrap("rollback");
    ReservationResponse sale = createSale(env, "600.00", 2);
    UUID i1 = sale.installments().get(0).id();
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
                            Instant.now(),
                            "PIX-RB",
                            null,
                            i1,
                            null,
                            RemainingBalanceStrategy.KEEP_ON_INSTALLMENT))))
        .andExpect(status().isCreated());

    doThrow(new RuntimeException("Simulated persistence failure"))
        .when(spyInstallmentRepository)
        .saveAllAndFlush(anyList());
    try {
      mockMvc
          .perform(
              put("/api/reservations/{id}/installments/schedule", sale.id())
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + env.token())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      objectMapper.writeValueAsString(
                          new UpdateReservationInstallmentScheduleRequest(
                              InstallmentConfigurationMode.EQUAL,
                              3,
                              LocalDate.of(2027, 2, 15),
                              null,
                              15,
                              null))))
          .andExpect(status().isInternalServerError());
    } finally {
      reset(spyInstallmentRepository);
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

    assertThat(after.installments()).hasSize(2);
    assertThat(after.installments().get(0).amount()).isEqualByComparingTo("300.00");
    assertThat(after.installments().get(0).paidAmount()).isEqualByComparingTo("100.00");
    assertThat(after.installments().get(0).outstandingBalance()).isEqualByComparingTo("200.00");
    assertThat(after.installments().get(1).amount()).isEqualByComparingTo("300.00");
    assertThat(after.payments()).hasSize(1);
  }

  @Test
  void shouldMaintainFinancialConsistencyUnderConcurrentPaymentAndReconfiguration() throws Exception {
    TestEnv env = bootstrap("concurrency");
    ReservationResponse sale = createSale(env, "600.00", 3);
    UUID i1 = sale.installments().get(0).id();

    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);

    Future<Boolean> payFuture =
        pool.submit(
            () -> {
              ready.countDown();
              start.await();
              try {
                paymentAllocationService.registerPayment(
                    env.companyId(),
                    sale.id(),
                    i1,
                    new BigDecimal("200.00"),
                    PaymentMethod.PIX,
                    Instant.now(),
                    "CONC-PAY",
                    null,
                    null,
                    null);
                return true;
              } catch (ConflictException | ObjectOptimisticLockingFailureException ex) {
                return false;
              }
            });

    Future<Boolean> reconfigFuture =
        pool.submit(
            () -> {
              br.com.financial.security.TenantContext.setCurrentCompanyId(env.companyId());
              SecurityContextHolder.getContext()
                  .setAuthentication(
                      new UsernamePasswordAuthenticationToken(
                          new AuthenticatedPrincipal(
                              env.accountId(),
                              br.com.financial.security.AccountType.COMPANY_ACCOUNT,
                              env.companyId(),
                              env.email()),
                          null,
                          List.of()));
              ready.countDown();
              start.await();
              try {
                reservationService.updateInstallmentSchedule(
                    sale.id(),
                    new UpdateReservationInstallmentScheduleRequest(
                        InstallmentConfigurationMode.EQUAL,
                        2,
                        LocalDate.of(2027, 2, 15),
                        null,
                        15,
                        null));
                return true;
              } catch (ConflictException | ObjectOptimisticLockingFailureException ex) {
                return false;
              } finally {
                SecurityContextHolder.clearContext();
                br.com.financial.security.TenantContext.clear();
              }
            });

    ready.await();
    start.countDown();
    boolean payOk = payFuture.get();
    boolean reconfigOk = reconfigFuture.get();
    pool.shutdown();

    assertThat(payOk || reconfigOk).isTrue();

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

    assertThat(after.paidAmount().add(after.outstandingBalance()))
        .isEqualByComparingTo(after.totalAmount());
    BigDecimal sumInstallments =
        after.installments().stream()
            .map(ReservationInstallmentResponse::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(sumInstallments).isEqualByComparingTo(after.totalAmount());
    assertThat(after.payments()).hasSize(payOk ? 1 : 0);
  }
}
