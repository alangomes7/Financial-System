package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.installment.dto.UpcomingPaymentItemResponse;
import br.com.financial.installment.dto.UpcomingPaymentsPageResponse;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentInputRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class UpcomingPaymentsIntegrationTest extends AbstractIntegrationTest {

  private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

  @Autowired private Clock clock;

  @Test
  void shouldReturnFilteredSortedPaginatedUpcomingPaymentsWithTenantIsolation() throws Exception {
    seedSystemAdmin("admin@upcoming.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@upcoming.com", "AdminPass123!");

    UUID companyAId =
        createCompany(
            adminTokens.accessToken(),
            "11222333000181",
            "Aviario Upcoming A",
            "alpha@upcoming.com",
            "alpha-login@upcoming.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Aviario Upcoming B",
        "beta@upcoming.com",
        "beta-login@upcoming.com");

    CompanySettings settingsA = new CompanySettings();
    settingsA.setCompanyId(companyAId);
    settingsA.setTimezone("America/Sao_Paulo");
    companySettingsRepository.save(settingsA);

    AuthTokenResponse companyATokens =
        login("/api/auth/login", "alpha-login@upcoming.com", "CompanyPass123!");
    AuthTokenResponse companyBTokens =
        login("/api/auth/login", "beta-login@upcoming.com", "CompanyPass123!");

    // Initially empty
    mockMvc
        .perform(
            get("/api/installments/upcoming")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0))
        .andExpect(jsonPath("$.totalPages").value(0))
        .andExpect(jsonPath("$.items").isEmpty());

    // System admin forbidden
    mockMvc
        .perform(
            get("/api/installments/upcoming")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    LocalDate today = clock.instant().atZone(SAO_PAULO).toLocalDate();

    CustomerResponse maria =
        createCustomer(companyATokens.accessToken(), "52998224725", "Maria Silva", "(11) 99999-0001");
    CustomerResponse joao =
        createCustomer(companyATokens.accessToken(), "39053344705", "Joao Souza", "(21) 98888-0002");
    ProductResponse product =
        createProduct(companyATokens.accessToken(), "Canario Belga", 20, new BigDecimal("500.00"));

    // Sale #001 (Maria):
    // #1: 100.00 due yesterday -> will be FULLY PAID (excluded)
    // #2: 100.10 due 3 days ago -> PARTIALLY PAID 33.37 -> OVERDUE, outstanding 66.73
    // #3: 150.00 due today -> DUE_TODAY, outstanding 150.00
    ReservationResponse mariaSale =
        createCustomSalle(
            companyATokens.accessToken(),
            maria.id(),
            product.id(),
            new BigDecimal("350.10"),
            List.of(
                new ReservationInstallmentInputRequest(
                    new BigDecimal("100.00"), true, today.minusDays(10), "Quitada"),
                new ReservationInstallmentInputRequest(
                    new BigDecimal("100.10"), true, today.minusDays(3), "Atrasada parcial"),
                new ReservationInstallmentInputRequest(
                    new BigDecimal("150.00"), true, today, "Vence hoje")));

    UUID mariaInst1 = mariaSale.installments().get(0).id();
    UUID mariaInst2 = mariaSale.installments().get(1).id();
    UUID mariaInst3 = mariaSale.installments().get(2).id();

    recordPayment(
        companyATokens.accessToken(),
        mariaSale.id(),
        mariaInst1,
        new BigDecimal("100.00"),
        null);
    recordPayment(
        companyATokens.accessToken(),
        mariaSale.id(),
        mariaInst2,
        new BigDecimal("33.37"),
        RemainingBalanceStrategy.KEEP_ON_INSTALLMENT);

    // Sale #002 (Joao):
    // #1: 200.00 due in 10 days -> PARTIALLY PAID 50.00 -> outstanding 150.00
    // #2: 80.25 due in 25 days -> UPCOMING, outstanding 80.25
    ReservationResponse joaoSale =
        createCustomSalle(
            companyATokens.accessToken(),
            joao.id(),
            product.id(),
            new BigDecimal("280.25"),
            List.of(
                new ReservationInstallmentInputRequest(
                    new BigDecimal("200.00"), true, today.plusDays(10), "Parcial futura"),
                new ReservationInstallmentInputRequest(
                    new BigDecimal("80.25"), true, today.plusDays(25), "Futura")));

    UUID joaoInst1 = joaoSale.installments().get(0).id();
    UUID joaoInst2 = joaoSale.installments().get(1).id();

    recordPayment(
        companyATokens.accessToken(),
        joaoSale.id(),
        joaoInst1,
        new BigDecimal("50.00"),
        RemainingBalanceStrategy.KEEP_ON_INSTALLMENT);

    // 1-6, 9, 11: Default ASC sort, excludes fully paid, calculates BigDecimal balances and statuses
    UpcomingPaymentsPageResponse allPage =
        fetchUpcoming(companyATokens.accessToken(), null, null, null, "asc", 0, 10);

    assertThat(allPage.totalElements()).isEqualTo(4);
    assertThat(allPage.totalPages()).isEqualTo(1);
    assertThat(allPage.totalOutstandingAmount()).isEqualByComparingTo("446.98");
    assertThat(allPage.overdueCount()).isEqualTo(1);
    assertThat(allPage.dueTodayCount()).isEqualTo(1);
    assertThat(allPage.upcomingCount()).isEqualTo(1);
    assertThat(allPage.partiallyPaidCount()).isEqualTo(2);

    assertThat(allPage.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(mariaInst2, mariaInst3, joaoInst1, joaoInst2);

    UpcomingPaymentItemResponse overdueItem = allPage.items().get(0);
    assertThat(overdueItem.paymentStatus()).isEqualTo(UpcomingPaymentStatus.OVERDUE);
    assertThat(overdueItem.overdue()).isTrue();
    assertThat(overdueItem.partiallyPaid()).isTrue();
    assertThat(overdueItem.daysOverdue()).isEqualTo(3L);
    assertThat(overdueItem.customerName()).isEqualTo("Maria Silva");
    assertThat(overdueItem.customerWhatsapp()).isEqualTo("(11) 99999-0001");
    assertThat(overdueItem.originalAmount()).isEqualByComparingTo("100.10");
    assertThat(overdueItem.paidAmount()).isEqualByComparingTo("33.37");
    assertThat(overdueItem.outstandingBalance()).isEqualByComparingTo("66.73");

    assertThat(allPage.items().get(1).paymentStatus()).isEqualTo(UpcomingPaymentStatus.DUE_TODAY);
    assertThat(allPage.items().get(2).paymentStatus()).isEqualTo(UpcomingPaymentStatus.PARTIALLY_PAID);
    assertThat(allPage.items().get(3).paymentStatus()).isEqualTo(UpcomingPaymentStatus.UPCOMING);

    // 7: Filter by customer
    UpcomingPaymentsPageResponse mariaOnly =
        fetchUpcoming(companyATokens.accessToken(), maria.id(), null, null, "asc", 0, 10);
    assertThat(mariaOnly.totalElements()).isEqualTo(2);
    assertThat(mariaOnly.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(mariaInst2, mariaInst3);

    // 8: Filter by payment status
    UpcomingPaymentsPageResponse overdueOnly =
        fetchUpcoming(
            companyATokens.accessToken(), null, UpcomingPaymentStatus.OVERDUE, null, "asc", 0, 10);
    assertThat(overdueOnly.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(mariaInst2);

    UpcomingPaymentsPageResponse dueTodayOnly =
        fetchUpcoming(
            companyATokens.accessToken(), null, UpcomingPaymentStatus.DUE_TODAY, null, "asc", 0, 10);
    assertThat(dueTodayOnly.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(mariaInst3);

    UpcomingPaymentsPageResponse partialOnly =
        fetchUpcoming(
            companyATokens.accessToken(),
            null,
            UpcomingPaymentStatus.PARTIALLY_PAID,
            null,
            "asc",
            0,
            10);
    assertThat(partialOnly.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(mariaInst2, joaoInst1);

    UpcomingPaymentsPageResponse upcomingOnly =
        fetchUpcoming(
            companyATokens.accessToken(), null, UpcomingPaymentStatus.UPCOMING, null, "asc", 0, 10);
    assertThat(upcomingOnly.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(joaoInst2);

    // Search by customer name & sale reference
    UpcomingPaymentsPageResponse searchByName =
        fetchUpcoming(companyATokens.accessToken(), null, null, "joao", "asc", 0, 10);
    assertThat(searchByName.totalElements()).isEqualTo(2);

    UpcomingPaymentsPageResponse searchByRef =
        fetchUpcoming(companyATokens.accessToken(), null, null, "#001", "asc", 0, 10);
    assertThat(searchByRef.totalElements()).isEqualTo(2);

    // 9 & 10: DESC sorting and pagination
    UpcomingPaymentsPageResponse page0 =
        fetchUpcoming(companyATokens.accessToken(), null, null, null, "desc", 0, 2);
    assertThat(page0.totalElements()).isEqualTo(4);
    assertThat(page0.totalPages()).isEqualTo(2);
    assertThat(page0.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(joaoInst2, joaoInst1);

    UpcomingPaymentsPageResponse page1 =
        fetchUpcoming(companyATokens.accessToken(), null, null, null, "desc", 1, 2);
    assertThat(page1.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(mariaInst3, mariaInst2);

    // 12: Multi-tenant isolation — Company B sees no installments
    UpcomingPaymentsPageResponse companyBPage =
        fetchUpcoming(companyBTokens.accessToken(), null, null, null, "asc", 0, 10);
    assertThat(companyBPage.totalElements()).isZero();
    assertThat(companyBPage.items()).isEmpty();
  }

  private UpcomingPaymentsPageResponse fetchUpcoming(
      String token,
      UUID customerId,
      UpcomingPaymentStatus status,
      String search,
      String sortDir,
      int page,
      int size)
      throws Exception {
    var req =
        get("/api/installments/upcoming")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .param("sortDir", sortDir)
            .param("page", String.valueOf(page))
            .param("size", String.valueOf(size));
    if (customerId != null) req = req.param("customerId", customerId.toString());
    if (status != null) req = req.param("status", status.name());
    if (search != null) req = req.param("search", search);

    MvcResult res = mockMvc.perform(req).andExpect(status().isOk()).andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), UpcomingPaymentsPageResponse.class);
  }

  private ReservationResponse createCustomSalle(
      String token,
      UUID customerId,
      UUID productId,
      BigDecimal totalAmount,
      List<ReservationInstallmentInputRequest> installments)
      throws Exception {
    CreateReservationRequest payload =
        new CreateReservationRequest(
            customerId,
            List.of(new CreateReservationItemRequest(productId, 1)),
            Instant.now(),
            null,
            totalAmount,
            BigDecimal.ZERO,
            null,
            installments.size(),
            null,
            null,
            null,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.CUSTOM,
            installments);

    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload)))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private void recordPayment(
      String token,
      UUID reservationId,
      UUID installmentId,
      BigDecimal amount,
      RemainingBalanceStrategy remainingStrategy)
      throws Exception {
    CreateReservationPaymentRequest payload =
        new CreateReservationPaymentRequest(
            amount,
            PaymentMethod.PIX,
            Instant.now(),
            null,
            null,
            installmentId,
            null,
            remainingStrategy);
    mockMvc
        .perform(
            post("/api/reservations/{id}/payments", reservationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)))
        .andExpect(status().isCreated());
  }

  private CustomerResponse createCustomer(String token, String cpf, String name, String whatsapp)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, whatsapp, null))))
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
