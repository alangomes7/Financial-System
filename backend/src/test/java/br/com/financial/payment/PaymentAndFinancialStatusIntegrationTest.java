package br.com.financial.payment;

import static org.assertj.core.api.Assertions.assertThat;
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
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.service.PaymentService;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.security.TenantContext;
import br.com.financial.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Clock;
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

class PaymentAndFinancialStatusIntegrationTest extends AbstractIntegrationTest {

  @Autowired private PaymentService paymentService;
  @Autowired private Clock clock;

  @Test
  void shouldHandlePartialPaymentsMethodsCancellationsRefundsOverdueAndTenantIsolation()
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

    // System Admin cannot access payments
    mockMvc
        .perform(
            get("/api/payments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    CustomerResponse customerA = createCustomer(companyATokens.accessToken(), "52998224725", "Alice");
    ProductResponse item =
        createProduct(companyATokens.accessToken(), "Consulting Package", 10, new BigDecimal("300.00"));

    LocalDate today = LocalDate.now(clock);

    // Draft sale cannot receive payments
    SaleResponse draftSale =
        createSale(
            companyATokens.accessToken(),
            customerA.id(),
            item.id(),
            1,
            1,
            today.plusDays(10),
            false);
    UUID draftInstallmentId = draftSale.installments().getFirst().id();
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", draftInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("100.00"), PaymentMethod.PIX, null, null, null))))
        .andExpect(status().isConflict());

    // Confirm sale -> R$300.00 single installment
    mockMvc
        .perform(
            post("/api/sales/{id}/confirm", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("UNPAID"))
        .andExpect(jsonPath("$.paidAmount").value(0.00))
        .andExpect(jsonPath("$.outstandingBalance").value(300.00));

    // Worked example: R$100 PIX + R$50 CASH + R$50 CREDIT_CARD -> paid R$200, outstanding R$100
    PaymentResponse p1 =
        registerPayment(
            companyATokens.accessToken(),
            draftInstallmentId,
            "100.00",
            PaymentMethod.PIX,
            "PIX-001");
    PaymentResponse p2 =
        registerPayment(
            companyATokens.accessToken(),
            draftInstallmentId,
            "50.00",
            PaymentMethod.CASH,
            null);
    registerPayment(
        companyATokens.accessToken(),
        draftInstallmentId,
        "50.00",
        PaymentMethod.CREDIT_CARD,
        "CC-003");

    mockMvc
        .perform(
            get("/api/installments/{id}", draftInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paidAmount").value(200.00))
        .andExpect(jsonPath("$.outstandingBalance").value(100.00))
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.overdue").value(false));

    mockMvc
        .perform(
            get("/api/sales/{id}", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paidAmount").value(200.00))
        .andExpect(jsonPath("$.outstandingBalance").value(100.00))
        .andExpect(jsonPath("$.financialStatus").value("PARTIALLY_PAID"));

    // Overpayment (100.01 > 100.00) -> 409 Conflict
    mockMvc
        .perform(
            post("/api/installments/{id}/payments", draftInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("100.01"), PaymentMethod.PIX, null, null, null))))
        .andExpect(status().isConflict());

    // Cannot cancel sale while CONFIRMED payments exist -> 409 Conflict
    mockMvc
        .perform(
            post("/api/sales/{id}/cancel", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());

    // Cancel Payment 2 (R$50 CASH) -> paid drops to 150.00, outstanding rises to 150.00
    mockMvc
        .perform(
            post("/api/payments/{id}/cancel", p2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new PaymentActionRequest("Entered by mistake"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    // Double cancel / refund after cancel -> 409 Conflict
    mockMvc
        .perform(
            post("/api/payments/{id}/cancel", p2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());
    mockMvc
        .perform(
            post("/api/payments/{id}/refund", p2.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            get("/api/installments/{id}", draftInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paidAmount").value(150.00))
        .andExpect(jsonPath("$.outstandingBalance").value(150.00))
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"));

    // Refund Payment 1 (R$100 PIX) -> paid drops to 50.00, outstanding 250.00
    mockMvc
        .perform(
            post("/api/payments/{id}/refund", p1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PaymentActionRequest("Refunded PIX"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REFUNDED"));

    // Pay remaining R$250.00 via BANK_TRANSFER -> PAID
    registerPayment(
        companyATokens.accessToken(),
        draftInstallmentId,
        "250.00",
        PaymentMethod.BANK_TRANSFER,
        "TED-999");

    mockMvc
        .perform(
            get("/api/installments/{id}", draftInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paidAmount").value(300.00))
        .andExpect(jsonPath("$.outstandingBalance").value(0.00))
        .andExpect(jsonPath("$.status").value("PAID"))
        .andExpect(jsonPath("$.overdue").value(false));

    mockMvc
        .perform(
            get("/api/sales/{id}", draftSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("PAID"));

    // Filter payments by paymentMethod
    mockMvc
        .perform(
            get("/api/payments")
                .param("saleId", draftSale.id().toString())
                .param("paymentMethod", "BANK_TRANSFER")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].transactionReference").value("TED-999"));

    // Past-due sale: unpaid -> OVERDUE, partially paid -> PARTIALLY_PAID + overdue=true + sale OVERDUE
    SaleResponse overdueSale =
        createSale(
            companyATokens.accessToken(),
            customerA.id(),
            item.id(),
            1,
            1,
            today.minusDays(3),
            true);
    UUID overdueInstallmentId = overdueSale.installments().getFirst().id();

    mockMvc
        .perform(
            get("/api/installments/{id}", overdueInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("OVERDUE"))
        .andExpect(jsonPath("$.overdue").value(true));

    registerPayment(
        companyATokens.accessToken(),
        overdueInstallmentId,
        "100.00",
        PaymentMethod.DEBIT_CARD,
        null);

    mockMvc
        .perform(
            get("/api/installments/{id}", overdueInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
        .andExpect(jsonPath("$.overdue").value(true))
        .andExpect(jsonPath("$.outstandingBalance").value(200.00));

    mockMvc
        .perform(
            get("/api/sales/{id}", overdueSale.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.financialStatus").value("OVERDUE"));

    mockMvc
        .perform(
            get("/api/installments")
                .param("overdueOnly", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(overdueInstallmentId.toString()));

    // Tenant isolation: Company B cannot read/register/cancel/refund Company A payments or installments
    mockMvc
        .perform(
            get("/api/payments/{id}", p1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/payments/{id}/cancel", p1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            post("/api/installments/{id}/payments", overdueInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreatePaymentRequest(
                            new BigDecimal("10.00"), PaymentMethod.PIX, null, null, null))))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            get("/api/installments/{id}", overdueInstallmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());
  }

  @Test
  void shouldPreventConcurrentOverpaymentOnSameInstallment() throws Exception {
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
    ProductResponse item =
        createProduct(companyATokens.accessToken(), "Service", 5, new BigDecimal("300.00"));
    SaleResponse sale =
        createSale(
            companyATokens.accessToken(),
            customer.id(),
            item.id(),
            1,
            1,
            LocalDate.now(clock).plusDays(10),
            true);
    UUID installmentId = sale.installments().getFirst().id();

    CountDownLatch readyLatch = new CountDownLatch(2);
    CountDownLatch startLatch = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);

    try {
      Callable<Throwable> payTask =
          () -> {
            readyLatch.countDown();
            startLatch.await();
            try {
              TenantContext.setCurrentCompanyId(companyId);
              paymentService.registerPayment(
                  installmentId,
                  new CreatePaymentRequest(
                      new BigDecimal("200.00"), PaymentMethod.PIX, null, null, null));
              return null;
            } catch (Throwable t) {
              return t;
            } finally {
              TenantContext.clear();
            }
          };

      Future<Throwable> f1 = executor.submit(payTask);
      Future<Throwable> f2 = executor.submit(payTask);

      readyLatch.await();
      startLatch.countDown();

      List<Throwable> outcomes = new ArrayList<>();
      outcomes.add(f1.get());
      outcomes.add(f2.get());

      assertThat(outcomes.stream().filter(t -> t == null).count()).isEqualTo(1);
      assertThat(outcomes.stream().filter(ConflictException.class::isInstance).count())
          .isEqualTo(1);

      mockMvc
          .perform(
              get("/api/installments/{id}", installmentId)
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.paidAmount").value(200.00))
          .andExpect(jsonPath("$.outstandingBalance").value(100.00))
          .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"));
    } finally {
      executor.shutdownNow();
    }
  }

  private PaymentResponse registerPayment(
      String token, UUID installmentId, String amount, PaymentMethod method, String reference)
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
                                new BigDecimal(amount), method, null, reference, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), PaymentResponse.class);
  }

  private SaleResponse createSale(
      String token,
      UUID customerId,
      UUID productId,
      int quantity,
      int installmentCount,
      LocalDate firstDueDate,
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
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(productId, quantity)),
                                installmentCount,
                                firstDueDate,
                                null,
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
