package br.com.financial.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.expense.AccountPayableModel;
import br.com.financial.expense.AccountPayableRepository;
import br.com.financial.expense.PayableStatus;
import br.com.financial.sale.AccountReceivableModel;
import br.com.financial.sale.AccountReceivableRepository;
import br.com.financial.sale.PaymentAllocationModel;
import br.com.financial.sale.PaymentAllocationRepository;
import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentMethod;
import br.com.financial.sale.PaymentModel;
import br.com.financial.sale.PaymentRepository;
import br.com.financial.sale.PaymentStatus;
import br.com.financial.sale.ReceivableStatus;
import br.com.financial.sale.SaleModel;
import br.com.financial.sale.SaleRepository;
import br.com.financial.sale.SaleStatus;
import br.com.financial.shared.exceptions.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

class PaymentServiceTest {

  private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-11-26T18:00:00Z"), BUSINESS_ZONE);

  private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
  private final PaymentAllocationRepository allocationRepository =
      mock(PaymentAllocationRepository.class);
  private final CashAccountRepository cashAccountRepository = mock(CashAccountRepository.class);
  private final AccountReceivableRepository receivableRepository =
      mock(AccountReceivableRepository.class);
  private final AccountPayableRepository payableRepository = mock(AccountPayableRepository.class);
  private final SaleRepository saleRepository = mock(SaleRepository.class);
  private final AuditService auditService = mock(AuditService.class);

  private PaymentService paymentService;
  private final UUID companyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();
  private final UUID cashAccountId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    paymentService =
        new PaymentService(
            paymentRepository,
            allocationRepository,
            cashAccountRepository,
            receivableRepository,
            payableRepository,
            saleRepository,
            auditService,
            FIXED_CLOCK);

    CashAccountModel pixAccount = new CashAccountModel();
    pixAccount.setId(cashAccountId);
    pixAccount.setCompanyId(companyId);
    pixAccount.setName("Conta PIX Principal");
    pixAccount.setChannelType(CashAccountType.PIX_ACCOUNT);
    pixAccount.setActive(true);
    when(cashAccountRepository.findByIdAndCompanyId(cashAccountId, companyId))
        .thenReturn(Optional.of(pixAccount));
    when(cashAccountRepository.findAllByCompanyIdOrderByNameAsc(companyId))
        .thenReturn(List.of(pixAccount));

    when(paymentRepository.save(any(PaymentModel.class)))
        .thenAnswer(
            inv -> {
              PaymentModel p = inv.getArgument(0);
              if (p.getId() == null) {
                p.setId(UUID.randomUUID());
              }
              return p;
            });
    when(allocationRepository.save(any(PaymentAllocationModel.class)))
        .thenAnswer(
            inv -> {
              PaymentAllocationModel a = inv.getArgument(0);
              if (a.getId() == null) {
                a.setId(UUID.randomUUID());
              }
              return a;
            });
    when(receivableRepository.save(any(AccountReceivableModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void fullPaymentClosesReceivableBalance() {
    SaleModel sale = pendingSale();
    AccountReceivableModel receivable = openReceivable(sale, new BigDecimal("750.00"));

    when(receivableRepository.findByIdAndCompanyIdForUpdate(receivable.getId(), companyId))
        .thenReturn(Optional.of(receivable));
    when(saleRepository.findWithCustomerByIdAndCompanyId(sale.getId(), companyId))
        .thenReturn(Optional.of(sale));
    when(receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId()))
        .thenReturn(List.of(receivable));

    PaymentResponse response =
        paymentService.postPayment(
            companyId,
            new PaymentPostRequest(
                PaymentDirection.RECEIPT,
                new BigDecimal("750.00"),
                LocalDate.of(2026, 11, 26),
                PaymentMethod.PIX,
                cashAccountId,
                "PIX-FULL",
                null,
                List.of(
                    new PaymentAllocationItemRequest(
                        receivable.getId(), null, new BigDecimal("750.00")))),
            "idem-full-1",
            actorId);

    assertThat(response.status()).isEqualTo(PaymentStatus.POSTED);
    assertThat(response.cashAccountName()).isEqualTo("Conta PIX Principal");
    assertThat(receivable.getAllocatedAmount()).isEqualByComparingTo("750.00");
    assertThat(receivable.getOutstandingAmount()).isEqualByComparingTo("0.00");
    assertThat(receivable.getStatus()).isEqualTo(ReceivableStatus.PAID);
    assertThat(sale.getStatus()).isEqualTo(SaleStatus.PAID);
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            eq(AccountType.COMPANY),
            eq(AuditAction.PAYMENT_POSTED),
            eq("PAYMENT"),
            eq(response.id()));
  }

  @Test
  void partialPaymentAndMultiplePartialPaymentsProduceExactRemainingBalance() {
    AccountPayableModel payable = openPayable(new BigDecimal("1000.00"));
    when(payableRepository.findByIdAndCompanyIdForUpdate(payable.getId(), companyId))
        .thenReturn(Optional.of(payable));

    paymentService.postPayment(
        companyId,
        new PaymentPostRequest(
            PaymentDirection.DISBURSEMENT,
            new BigDecimal("250.00"),
            LocalDate.of(2026, 11, 20),
            PaymentMethod.PIX,
            cashAccountId,
            "P1",
            null,
            List.of(
                new PaymentAllocationItemRequest(null, payable.getId(), new BigDecimal("250.00")))),
        "idem-p1",
        actorId);

    assertThat(payable.getStatus()).isEqualTo(PayableStatus.PARTIALLY_PAID);
    assertThat(payable.getAllocatedAmount()).isEqualByComparingTo("250.00");
    assertThat(payable.getOutstandingAmount()).isEqualByComparingTo("750.00");

    paymentService.postPayment(
        companyId,
        new PaymentPostRequest(
            PaymentDirection.DISBURSEMENT,
            new BigDecimal("350.50"),
            LocalDate.of(2026, 11, 22),
            PaymentMethod.BANK_TRANSFER,
            cashAccountId,
            "P2",
            null,
            List.of(
                new PaymentAllocationItemRequest(null, payable.getId(), new BigDecimal("350.50")))),
        "idem-p2",
        actorId);

    assertThat(payable.getStatus()).isEqualTo(PayableStatus.PARTIALLY_PAID);
    assertThat(payable.getAllocatedAmount()).isEqualByComparingTo("600.50");
    assertThat(payable.getOutstandingAmount()).isEqualByComparingTo("399.50");

    assertThatThrownBy(
            () ->
                paymentService.postPayment(
                    companyId,
                    new PaymentPostRequest(
                        PaymentDirection.DISBURSEMENT,
                        new BigDecimal("399.51"),
                        LocalDate.of(2026, 11, 26),
                        PaymentMethod.PIX,
                        cashAccountId,
                        "P-OVER",
                        null,
                        List.of(
                            new PaymentAllocationItemRequest(
                                null, payable.getId(), new BigDecimal("399.51")))),
                    "idem-over",
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("exceeds payable outstanding balance");

    paymentService.postPayment(
        companyId,
        new PaymentPostRequest(
            PaymentDirection.DISBURSEMENT,
            new BigDecimal("399.50"),
            LocalDate.of(2026, 11, 26),
            PaymentMethod.PIX,
            cashAccountId,
            "P3",
            null,
            List.of(
                new PaymentAllocationItemRequest(null, payable.getId(), new BigDecimal("399.50")))),
        "idem-p3",
        actorId);

    assertThat(payable.getStatus()).isEqualTo(PayableStatus.PAID);
    assertThat(payable.getAllocatedAmount()).isEqualByComparingTo("1000.00");
    assertThat(payable.getOutstandingAmount()).isEqualByComparingTo("0.00");
  }

  @Test
  void duplicateRequestsWithSameIdempotencyKeyDoNotDuplicatePayments() {
    AccountPayableModel payable = openPayable(new BigDecimal("400.00"));
    Map<String, PaymentModel> idempotencyStore = new ConcurrentHashMap<>();

    when(payableRepository.findByIdAndCompanyIdForUpdate(payable.getId(), companyId))
        .thenReturn(Optional.of(payable));
    when(paymentRepository.findByCompanyIdAndIdempotencyKey(eq(companyId), any()))
        .thenAnswer(inv -> Optional.ofNullable(idempotencyStore.get(inv.getArgument(1))));
    when(paymentRepository.save(any(PaymentModel.class)))
        .thenAnswer(
            inv -> {
              PaymentModel p = inv.getArgument(0);
              if (p.getId() == null) {
                p.setId(UUID.randomUUID());
              }
              if (p.getIdempotencyKey() != null) {
                idempotencyStore.put(p.getIdempotencyKey(), p);
              }
              return p;
            });

    PaymentPostRequest request =
        new PaymentPostRequest(
            PaymentDirection.DISBURSEMENT,
            new BigDecimal("150.00"),
            LocalDate.of(2026, 11, 26),
            PaymentMethod.PIX,
            cashAccountId,
            "DUP-CHECK",
            "idem-key-xyz",
            List.of(
                new PaymentAllocationItemRequest(null, payable.getId(), new BigDecimal("150.00"))));

    PaymentResponse first = paymentService.postPayment(companyId, request, null, actorId);
    PaymentResponse second =
        paymentService.postPayment(companyId, request, "idem-key-xyz", actorId);

    assertThat(second.id()).isEqualTo(first.id());
    assertThat(payable.getAllocatedAmount()).isEqualByComparingTo("150.00");
    assertThat(payable.getOutstandingAmount()).isEqualByComparingTo("250.00");
    verify(paymentRepository, times(1)).save(any(PaymentModel.class));
  }

  @Test
  void reversalRestoresCorrectOutstandingBalanceAndAuditsCompensatingEvent() {
    SaleModel sale = pendingSale();
    AccountReceivableModel receivable = openReceivable(sale, new BigDecimal("500.00"));
    receivable.setAllocatedAmount(new BigDecimal("500.00"));
    receivable.setOutstandingAmount(new BigDecimal("0.00"));
    receivable.setStatus(ReceivableStatus.PAID);
    sale.setStatus(SaleStatus.PAID);

    PaymentModel original = new PaymentModel();
    original.setId(UUID.randomUUID());
    original.setCompanyId(companyId);
    original.setDirection(PaymentDirection.RECEIPT);
    original.setAmount(new BigDecimal("500.00"));
    original.setPaymentDate(LocalDate.of(2026, 11, 25));
    original.setMethod(PaymentMethod.PIX);
    original.setCashAccountId(cashAccountId);
    original.setStatus(PaymentStatus.POSTED);
    original.setCreatedBy(actorId);

    PaymentAllocationModel allocation = new PaymentAllocationModel();
    allocation.setId(UUID.randomUUID());
    allocation.setCompanyId(companyId);
    allocation.setPayment(original);
    allocation.setReceivable(receivable);
    allocation.setAmount(new BigDecimal("500.00"));

    when(paymentRepository.findByIdAndCompanyIdForUpdate(original.getId(), companyId))
        .thenReturn(Optional.of(original));
    when(paymentRepository.findByCompanyIdAndReversesPaymentIdAndRefundTrueAndStatus(
            companyId, original.getId(), PaymentStatus.POSTED))
        .thenReturn(List.of());
    when(allocationRepository.findByCompanyIdAndPaymentIdOrderByCreatedAtAsc(
            companyId, original.getId()))
        .thenReturn(List.of(allocation));
    when(receivableRepository.findByIdAndCompanyIdForUpdate(receivable.getId(), companyId))
        .thenReturn(Optional.of(receivable));
    when(saleRepository.findWithCustomerByIdAndCompanyId(sale.getId(), companyId))
        .thenReturn(Optional.of(sale));
    when(receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId()))
        .thenReturn(List.of(receivable));

    PaymentResponse compensating =
        paymentService.reversePayment(
            companyId,
            original.getId(),
            new PaymentReversalRequest(
                "PIX devolvido por inconsistência", LocalDate.of(2026, 11, 26)),
            "idem-rev-1",
            actorId);

    assertThat(original.getStatus()).isEqualTo(PaymentStatus.REVERSED);
    assertThat(original.getReversalReason()).isEqualTo("PIX devolvido por inconsistência");
    assertThat(original.getReversedAt()).isEqualTo(Instant.now(FIXED_CLOCK));
    assertThat(original.getReversedBy()).isEqualTo(actorId);

    assertThat(compensating.direction()).isEqualTo(PaymentDirection.DISBURSEMENT);
    assertThat(compensating.reversesPaymentId()).isEqualTo(original.getId());
    assertThat(compensating.amount()).isEqualByComparingTo("500.00");

    assertThat(receivable.getAllocatedAmount()).isEqualByComparingTo("0.00");
    assertThat(receivable.getOutstandingAmount()).isEqualByComparingTo("500.00");
    assertThat(receivable.getStatus()).isEqualTo(ReceivableStatus.OPEN);
    assertThat(sale.getStatus()).isEqualTo(SaleStatus.PENDING);

    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            eq(AccountType.COMPANY),
            eq(AuditAction.PAYMENT_REVERSED),
            eq("PAYMENT"),
            eq(original.getId()));
  }

  @Test
  void concurrentPaymentAttemptsCannotOverpayDueToRowLocking() throws Exception {
    AccountPayableModel payable = openPayable(new BigDecimal("500.00"));
    ReentrantLock rowLock = new ReentrantLock();

    when(payableRepository.findByIdAndCompanyIdForUpdate(payable.getId(), companyId))
        .thenAnswer(
            inv -> {
              rowLock.lock();
              return Optional.of(payable);
            });
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    ExecutorService executor = Executors.newFixedThreadPool(2);
    CountDownLatch startGate = new CountDownLatch(1);
    AtomicInteger successes = new AtomicInteger();
    AtomicInteger rejectedOverpayments = new AtomicInteger();

    Runnable attempt =
        () -> {
          try {
            startGate.await();
            paymentService.postPayment(
                companyId,
                new PaymentPostRequest(
                    PaymentDirection.DISBURSEMENT,
                    new BigDecimal("500.00"),
                    LocalDate.of(2026, 11, 26),
                    PaymentMethod.PIX,
                    cashAccountId,
                    "RACE-" + Thread.currentThread().getName(),
                    null,
                    List.of(
                        new PaymentAllocationItemRequest(
                            null, payable.getId(), new BigDecimal("500.00")))),
                null,
                actorId);
            successes.incrementAndGet();
          } catch (BusinessRuleException ex) {
            rejectedOverpayments.incrementAndGet();
          } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
          } finally {
            if (rowLock.isHeldByCurrentThread()) {
              rowLock.unlock();
            }
          }
        };

    Future<?> f1 = executor.submit(attempt);
    Future<?> f2 = executor.submit(attempt);
    startGate.countDown();
    f1.get();
    f2.get();
    executor.shutdown();

    assertThat(successes.get()).isEqualTo(1);
    assertThat(rejectedOverpayments.get()).isEqualTo(1);
    assertThat(payable.getAllocatedAmount()).isEqualByComparingTo("500.00");
    assertThat(payable.getOutstandingAmount()).isEqualByComparingTo("0.00");
    assertThat(payable.getStatus()).isEqualTo(PayableStatus.PAID);
  }

  @Test
  void roundingDecimalPrecisionCashFlowAndReconciliationAreConsistent() {
    SaleModel sale = pendingSale();
    AccountReceivableModel receivable = openReceivable(sale, new BigDecimal("100.00"));
    AccountPayableModel payable = openPayable(new BigDecimal("40.00"));

    List<PaymentModel> postedPayments = new ArrayList<>();
    List<PaymentAllocationModel> postedAllocations = new ArrayList<>();

    when(receivableRepository.findByIdAndCompanyIdForUpdate(receivable.getId(), companyId))
        .thenReturn(Optional.of(receivable));
    when(payableRepository.findByIdAndCompanyIdForUpdate(payable.getId(), companyId))
        .thenReturn(Optional.of(payable));
    when(saleRepository.findWithCustomerByIdAndCompanyId(sale.getId(), companyId))
        .thenReturn(Optional.of(sale));
    when(receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId()))
        .thenReturn(List.of(receivable));
    when(paymentRepository.save(any(PaymentModel.class)))
        .thenAnswer(
            inv -> {
              PaymentModel p = inv.getArgument(0);
              if (p.getId() == null) {
                p.setId(UUID.randomUUID());
              }
              postedPayments.add(p);
              return p;
            });
    when(allocationRepository.save(any(PaymentAllocationModel.class)))
        .thenAnswer(
            inv -> {
              PaymentAllocationModel a = inv.getArgument(0);
              if (a.getId() == null) {
                a.setId(UUID.randomUUID());
              }
              postedAllocations.add(a);
              return a;
            });

    for (String part : List.of("33.33", "33.33", "33.34")) {
      paymentService.postPayment(
          companyId,
          new PaymentPostRequest(
              PaymentDirection.RECEIPT,
              new BigDecimal(part),
              LocalDate.of(2026, 11, 25),
              PaymentMethod.PIX,
              cashAccountId,
              null,
              null,
              List.of(
                  new PaymentAllocationItemRequest(
                      receivable.getId(), null, new BigDecimal(part)))),
          null,
          actorId);
    }

    paymentService.postPayment(
        companyId,
        new PaymentPostRequest(
            PaymentDirection.DISBURSEMENT,
            new BigDecimal("40.00"),
            LocalDate.of(2026, 11, 26),
            PaymentMethod.BOLETO,
            cashAccountId,
            null,
            null,
            List.of(
                new PaymentAllocationItemRequest(null, payable.getId(), new BigDecimal("40.00")))),
        null,
        actorId);

    assertThat(receivable.getStatus()).isEqualTo(ReceivableStatus.PAID);
    assertThat(receivable.getOutstandingAmount()).isEqualByComparingTo("0.00");

    when(paymentRepository.findAll(
            ArgumentMatchers.<Specification<PaymentModel>>any(), any(Sort.class)))
        .thenReturn(postedPayments);
    CashFlowSummaryResponse cashFlow =
        paymentService.getCashFlowSummary(
            companyId, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, null);

    assertThat(cashFlow.accountingBasis()).isEqualTo("CASH_BASIS");
    assertThat(cashFlow.totalInflows()).isEqualByComparingTo("100.00");
    assertThat(cashFlow.totalOutflows()).isEqualByComparingTo("40.00");
    assertThat(cashFlow.netCashMovement()).isEqualByComparingTo("60.00");
    assertThat(cashFlow.postedTransactionCount()).isEqualTo(4);
    assertThat(cashFlow.dailyMovements()).hasSize(2);

    when(receivableRepository.findAllByCompanyId(companyId)).thenReturn(List.of(receivable));
    when(payableRepository.findAllByCompanyId(companyId)).thenReturn(List.of(payable));
    when(allocationRepository.findAllByCompanyIdAndPaymentStatus(companyId, PaymentStatus.POSTED))
        .thenReturn(postedAllocations);

    BalanceReconciliationResponse reconciliation =
        paymentService.reconcileBalances(companyId, actorId);
    assertThat(reconciliation.balanced()).isTrue();
    assertThat(reconciliation.discrepancies()).isEmpty();
    assertThat(reconciliation.totalReceivableOutstanding()).isEqualByComparingTo("0.00");
    assertThat(reconciliation.totalPayableOutstanding()).isEqualByComparingTo("0.00");
  }

  private SaleModel pendingSale() {
    SaleModel sale = new SaleModel();
    sale.setId(UUID.randomUUID());
    sale.setCompanyId(companyId);
    sale.setStatus(SaleStatus.PENDING);
    return sale;
  }

  private AccountReceivableModel openReceivable(SaleModel sale, BigDecimal amount) {
    AccountReceivableModel r = new AccountReceivableModel();
    r.setId(UUID.randomUUID());
    r.setCompanyId(companyId);
    r.setSale(sale);
    r.setOriginalAmount(amount);
    r.setAllocatedAmount(new BigDecimal("0.00"));
    r.setOutstandingAmount(amount);
    r.setDueDate(LocalDate.of(2026, 12, 10));
    r.setStatus(ReceivableStatus.OPEN);
    return r;
  }

  private AccountPayableModel openPayable(BigDecimal amount) {
    AccountPayableModel p = new AccountPayableModel();
    p.setId(UUID.randomUUID());
    p.setCompanyId(companyId);
    p.setOriginalAmount(amount);
    p.setAllocatedAmount(new BigDecimal("0.00"));
    p.setOutstandingAmount(amount);
    p.setDueDate(LocalDate.of(2026, 12, 10));
    p.setStatus(PayableStatus.OPEN);
    return p;
  }
}
