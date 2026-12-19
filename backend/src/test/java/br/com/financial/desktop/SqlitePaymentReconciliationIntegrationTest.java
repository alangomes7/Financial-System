package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.dto.UpdatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reconciliation.dto.ApplyCustomerCreditRequest;
import br.com.financial.reconciliation.dto.CustomerReconciliationSummaryResponse;
import br.com.financial.reconciliation.dto.SettleCustomerDebitRequest;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqlitePaymentReconciliationIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldReconcileSaleOverpaymentAndUnderpaymentBackwardFromLastInstallments()
      throws Exception {
    String token = initializeCompanyAndLogin();
    CustomerResponse customer = createCustomer(token, "52998224725", "Cliente Conciliacao");
    ProductResponse product = createProduct(token, "Produto 300", 10, new BigDecimal("300.00"));

    // Sale #1: total 300.00 split into 3 installments of 100.00 each
    SaleResponse sale1 = createSale(token, customer.id(), product.id(), 3);
    assertThat(sale1.totalAmount()).isEqualByComparingTo("300.00");
    UUID inst1Id = sale1.installments().get(0).id();

    Instant fixedPaymentDate = Instant.parse("2026-12-01T12:00:00Z");

    // 1. Overpayment on inst #1: pay 150.00 -> inst #3 reduced to 50.00, inst #2 stays 100.00
    PaymentResponse pay1 =
        registerSalePayment(
            token,
            inst1Id,
            new CreatePaymentRequest(
                new BigDecimal("150.00"), PaymentMethod.PIX, fixedPaymentDate, null, null, false));

    SaleResponse afterOverpay = getSale(token, sale1.id());
    assertThat(afterOverpay.totalAmount()).isEqualByComparingTo("300.00");
    assertThat(afterOverpay.installments().get(0).amount()).isEqualByComparingTo("100.00");
    assertThat(afterOverpay.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(afterOverpay.installments().get(2).amount()).isEqualByComparingTo("50.00");
    assertThat(afterOverpay.paidAmount()).isEqualByComparingTo("150.00");
    assertThat(afterOverpay.outstandingBalance()).isEqualByComparingTo("150.00");
    assertThat(afterOverpay.paidAmount().add(afterOverpay.outstandingBalance()))
        .isEqualByComparingTo(afterOverpay.totalAmount());

    // Historical payment preserved
    PaymentResponse fetchedPay1 = getPayment(token, pay1.id());
    assertThat(fetchedPay1.amount()).isEqualByComparingTo("150.00");
    assertThat(fetchedPay1.paymentMethod()).isEqualTo(PaymentMethod.PIX);
    assertThat(fetchedPay1.paymentDate()).isEqualTo(fixedPaymentDate);

    // 2. Larger overpayment on inst #1: edit payment to 250.00 -> inst #3 eliminated (0.00), inst #2 reduced to 50.00
    mockMvc
        .perform(
            put("/api/payments/" + pay1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdatePaymentRequest(
                            new BigDecimal("250.00"),
                            PaymentMethod.PIX,
                            fixedPaymentDate,
                            null,
                            "Adjusted to 250",
                            false))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.amount").value(250.0));

    SaleResponse afterEdit250 = getSale(token, sale1.id());
    assertThat(afterEdit250.totalAmount()).isEqualByComparingTo("300.00");
    assertThat(afterEdit250.installments().get(1).amount()).isEqualByComparingTo("50.00");
    assertThat(afterEdit250.installments().get(2).amount()).isEqualByComparingTo("0.00");
    assertThat(afterEdit250.paidAmount()).isEqualByComparingTo("250.00");
    assertThat(afterEdit250.outstandingBalance()).isEqualByComparingTo("50.00");

    // 3. Edit payment to 350.00 -> exceeds total 300.00 -> inst #2 & #3 become 0.00, NO credit generated
    mockMvc
        .perform(
            put("/api/payments/" + pay1.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdatePaymentRequest(
                            new BigDecimal("350.00"),
                            PaymentMethod.PIX,
                            fixedPaymentDate,
                            null,
                            "Adjusted to 350",
                            false))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.amount").value(350.0));

    SaleResponse afterEdit350 = getSale(token, sale1.id());
    assertThat(afterEdit350.totalAmount()).isEqualByComparingTo("300.00");
    assertThat(afterEdit350.installments().get(1).amount()).isEqualByComparingTo("0.00");
    assertThat(afterEdit350.installments().get(2).amount()).isEqualByComparingTo("0.00");
    assertThat(afterEdit350.outstandingBalance()).isEqualByComparingTo("0.00");

    CustomerReconciliationSummaryResponse summaryNoCredit =
        getReconciliationSummary(token, customer.id());
    assertThat(summaryNoCredit.totalAvailableCredits()).isEqualByComparingTo("0.00");
    assertThat(summaryNoCredit.credits()).isEmpty();

    // Verify customer financial history exposes zero credits & recorded adjustments
    mockMvc
        .perform(
            get("/api/customers/" + customer.id() + "/financial-history")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalAvailableCredits").value(0.0))
        .andExpect(jsonPath("$.credits.length()").value(0))
        .andExpect(jsonPath("$.reconciliationAdjustments").isNotEmpty());

    // 4. Sale #2 underpayment on inst #1 with carryForwardUnderpayment=false -> automatically moves difference to final installment
    SaleResponse sale2 = createSale(token, customer.id(), product.id(), 3);
    PaymentResponse underpay1 =
        registerSalePayment(
            token,
            sale2.installments().get(0).id(),
            new CreatePaymentRequest(
                new BigDecimal("60.00"), PaymentMethod.CASH, fixedPaymentDate, null, null, false));

    SaleResponse sale2AfterUnderpay = getSale(token, sale2.id());
    assertThat(sale2AfterUnderpay.totalAmount()).isEqualByComparingTo("300.00");
    assertThat(sale2AfterUnderpay.installments().get(0).amount()).isEqualByComparingTo("60.00");
    assertThat(sale2AfterUnderpay.installments().get(0).status().name()).isEqualTo("PAID");
    assertThat(sale2AfterUnderpay.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(sale2AfterUnderpay.installments().get(2).amount()).isEqualByComparingTo("140.00");
    assertThat(sale2AfterUnderpay.paidAmount()).isEqualByComparingTo("60.00");
    assertThat(sale2AfterUnderpay.outstandingBalance()).isEqualByComparingTo("240.00");
    assertThat(sale2AfterUnderpay.paidAmount().add(sale2AfterUnderpay.outstandingBalance()))
        .isEqualByComparingTo(sale2AfterUnderpay.totalAmount());

    PaymentResponse fetchedUnderpay1 = getPayment(token, underpay1.id());
    assertThat(fetchedUnderpay1.amount()).isEqualByComparingTo("60.00");
    assertThat(fetchedUnderpay1.paymentMethod()).isEqualTo(PaymentMethod.CASH);
    assertThat(fetchedUnderpay1.paymentDate()).isEqualTo(fixedPaymentDate);

    // 5. Underpay final installment -> remaining balance stays on final installment, NO CustomerDebit created
    registerSalePayment(
        token,
        sale2.installments().get(2).id(),
        new CreatePaymentRequest(
            new BigDecimal("100.00"), PaymentMethod.PIX, null, null, null, false));

    SaleResponse sale2AfterFinalUnderpay = getSale(token, sale2.id());
    assertThat(sale2AfterFinalUnderpay.installments().get(2).amount())
        .isEqualByComparingTo("140.00");
    assertThat(sale2AfterFinalUnderpay.installments().get(2).paidAmount())
        .isEqualByComparingTo("100.00");
    assertThat(sale2AfterFinalUnderpay.installments().get(2).outstandingBalance())
        .isEqualByComparingTo("40.00");
    assertThat(sale2AfterFinalUnderpay.paidAmount()).isEqualByComparingTo("160.00");
    assertThat(sale2AfterFinalUnderpay.outstandingBalance()).isEqualByComparingTo("140.00");
    assertThat(sale2AfterFinalUnderpay.paidAmount().add(sale2AfterFinalUnderpay.outstandingBalance()))
        .isEqualByComparingTo(sale2AfterFinalUnderpay.totalAmount());

    CustomerReconciliationSummaryResponse summaryNoDebit =
        getReconciliationSummary(token, customer.id());
    assertThat(summaryNoDebit.totalOutstandingDebits()).isEqualByComparingTo("0.00");
    assertThat(summaryNoDebit.debits()).isEmpty();
  }

  @Test
  void shouldReconcileReservationOverpaymentBackwardWithoutCreditAndRestoreOnDelete()
      throws Exception {
    String token = initializeCompanyAndLogin();
    CustomerResponse customer = createCustomer(token, "11144477735", "Cliente Reserva");
    ProductResponse product = createProduct(token, "Ave Especial", 5, new BigDecimal("300.00"));

    // Reservation total 300.00 split into 3 installments of 100.00
    MvcResult createRes =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customer.id(),
                                List.of(new CreateReservationItemRequest(product.id(), 1)),
                                Instant.now(),
                                null,
                                new BigDecimal("300.00"),
                                null,
                                3,
                                LocalDate.now().plusDays(15),
                                15))))
            .andExpect(status().isCreated())
            .andReturn();
    ReservationResponse res =
        objectMapper.readValue(createRes.getResponse().getContentAsString(), ReservationResponse.class);
    UUID resInst1Id = res.installments().get(0).id();

    // Overpay reservation installment #1 with 150.00 -> inst #3 reduced to 50.00, inst #2 stays 100.00, NO credit
    MvcResult payRes =
        mockMvc
            .perform(
                post("/api/reservations/" + res.id() + "/payments")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationPaymentRequest(
                                new BigDecimal("150.00"),
                                PaymentMethod.PIX,
                                null,
                                null,
                                null,
                                resInst1Id,
                                false))))
            .andExpect(status().isCreated())
            .andReturn();
    ReservationPaymentResponse payment =
        objectMapper.readValue(
            payRes.getResponse().getContentAsString(), ReservationPaymentResponse.class);

    ReservationResponse afterPay = getReservation(token, res.id());
    assertThat(afterPay.totalAmount()).isEqualByComparingTo("300.00");
    assertThat(afterPay.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(afterPay.installments().get(2).amount()).isEqualByComparingTo("50.00");

    CustomerReconciliationSummaryResponse afterPaySummary =
        getReconciliationSummary(token, customer.id());
    assertThat(afterPaySummary.totalAvailableCredits()).isEqualByComparingTo("0.00");
    assertThat(afterPaySummary.credits()).isEmpty();

    // Delete the payment -> inst #3 restored to 100.00!
    mockMvc
        .perform(
            delete("/api/reservations/" + res.id() + "/payments/" + payment.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    ReservationResponse afterDelete = getReservation(token, res.id());
    assertThat(afterDelete.totalAmount()).isEqualByComparingTo("300.00");
    assertThat(afterDelete.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(afterDelete.installments().get(2).amount()).isEqualByComparingTo("100.00");
    assertThat(afterDelete.paidAmount()).isEqualByComparingTo("0.00");
  }

  private String initializeCompanyAndLogin() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Empresa Reconciliacao",
                                "rec@empresa.test",
                                "+5511999990000",
                                null,
                                "rec@login.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse auth =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);
    return auth.accessToken();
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
                            new CreateCustomerRequest(cpf, name, null, "+5511988887777", null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(String token, String name, int qty, BigDecimal price)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(new CreateProductRequest(name, qty, price))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private SaleResponse createSale(String token, UUID customerId, UUID productId, int installments)
      throws Exception {
    MvcResult res =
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
                                List.of(new CreateSaleItemRequest(productId, 1)),
                                installments,
                                LocalDate.now().plusDays(15),
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }

  private SaleResponse getSale(String token, UUID saleId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(get("/api/sales/" + saleId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }

  private ReservationResponse getReservation(String token, UUID reservationId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                get("/api/reservations/" + reservationId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private PaymentResponse getPayment(String token, UUID paymentId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                get("/api/payments/" + paymentId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), PaymentResponse.class);
  }

  private PaymentResponse registerSalePayment(
      String token, UUID installmentId, CreatePaymentRequest request) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/installments/" + installmentId + "/payments")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), PaymentResponse.class);
  }

  private CustomerReconciliationSummaryResponse getReconciliationSummary(
      String token, UUID customerId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                get("/api/reconciliation/customers/" + customerId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(
        res.getResponse().getContentAsString(), CustomerReconciliationSummaryResponse.class);
  }
}
