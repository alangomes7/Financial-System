package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.InstallmentCalculationService;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.payment.entity.InstallmentBalanceAdjustment;
import br.com.financial.payment.entity.PaymentAllocation;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.payment.repository.InstallmentBalanceAdjustmentRepository;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentAllocationService;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.dto.ReservationInstallmentInputRequest;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationInstallmentScheduleRequest;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.mapper.ReservationMapper;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationItemRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.reservation.repository.ReservationStatusHistoryRepository;
import br.com.financial.reservation.service.ReservationCalculationService;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.security.PasswordConfirmationService;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReservationInstallmentReconfigurationServiceTest {

  private static final UUID COMPANY_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID CUSTOMER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");
  private static final UUID RESERVATION_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  @Mock private ReservationRepository reservationRepository;
  @Mock private ReservationItemRepository reservationItemRepository;
  @Mock private ReservationInstallmentRepository installmentRepository;
  @Mock private ReservationPaymentRepository paymentRepository;
  @Mock private ReservationStatusHistoryRepository statusHistoryRepository;
  @Mock private CompanyRepository companyRepository;
  @Mock private CustomerRepository customerRepository;
  @Mock private ProductRepository productRepository;
  @Mock private InventoryService inventoryService;
  @Mock private StockMovementRepository stockMovementRepository;
  @Mock private PaymentAllocationService paymentAllocationService;
  @Mock private PaymentAllocationRepository allocationRepository;
  @Mock private InstallmentBalanceAdjustmentRepository balanceAdjustmentRepository;
  @Mock private TenantAccessGuard tenantAccessGuard;
  @Mock private PasswordConfirmationService passwordConfirmationService;

  private final Clock clock = Clock.fixed(Instant.parse("2027-01-10T12:00:00Z"), ZoneOffset.UTC);
  private ReservationService service;

  private Map<UUID, ReservationInstallment> store;
  private List<ReservationPayment> paymentStore;
  private List<PaymentAllocation> allocationStore;
  private List<InstallmentBalanceAdjustment> savedAdjustments;

  @BeforeEach
  void setUp() {
    store = new LinkedHashMap<>();
    paymentStore = new ArrayList<>();
    allocationStore = new ArrayList<>();
    savedAdjustments = new ArrayList<>();

    service =
        new ReservationService(
            reservationRepository,
            reservationItemRepository,
            installmentRepository,
            paymentRepository,
            statusHistoryRepository,
            companyRepository,
            customerRepository,
            productRepository,
            inventoryService,
            stockMovementRepository,
            new InstallmentCalculationService(),
            new ReservationCalculationService(),
            new ReservationMapper(new FinancialStatusService(), clock),
            paymentAllocationService,
            allocationRepository,
            balanceAdjustmentRepository,
            tenantAccessGuard,
            passwordConfirmationService,
            clock);

    when(tenantAccessGuard.requireTenantId()).thenReturn(COMPANY_ID);
  }

  private void wireStatefulRepositories(Reservation reservation) {
    when(reservationRepository.findByIdAndCompanyIdForUpdate(RESERVATION_ID, COMPANY_ID))
        .thenReturn(Optional.of(reservation));
    org.mockito.Mockito.lenient()
        .when(reservationRepository.saveAndFlush(any(Reservation.class)))
        .thenAnswer(
            inv -> {
              Reservation r = inv.getArgument(0);
              r.setVersion((r.getVersion() == null ? 0L : r.getVersion()) + 1L);
              return r;
            });

    when(installmentRepository.findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
            COMPANY_ID, RESERVATION_ID))
        .thenAnswer(
            inv ->
                store.values().stream()
                    .sorted(
                        java.util.Comparator.comparingInt(
                            ReservationInstallment::getInstallmentNumber))
                    .toList());
    org.mockito.Mockito.lenient()
        .when(installmentRepository.saveAllAndFlush(anyList()))
        .thenAnswer(
            inv -> {
              List<ReservationInstallment> list = inv.getArgument(0);
              for (ReservationInstallment i : list) {
                if (i.getId() == null) {
                  i.setId(UUID.randomUUID());
                }
                store.put(i.getId(), i);
              }
              return list;
            });
    org.mockito.Mockito.lenient()
        .doAnswer(
            inv -> {
              Iterable<ReservationInstallment> toDel = inv.getArgument(0);
              for (ReservationInstallment i : toDel) {
                store.remove(i.getId());
              }
              return null;
            })
        .when(installmentRepository)
        .deleteAll(anyCollection());

    when(paymentRepository.findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
            COMPANY_ID, RESERVATION_ID))
        .thenAnswer(inv -> List.copyOf(paymentStore));
    when(paymentRepository.sumConfirmedAmountByCompanyIdAndReservationId(
            COMPANY_ID, RESERVATION_ID))
        .thenAnswer(
            inv ->
                paymentStore.stream()
                    .filter(p -> p.getStatus() == PaymentStatus.CONFIRMED)
                    .map(ReservationPayment::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));

    when(allocationRepository.findAllByCompanyIdAndReservationId(COMPANY_ID, RESERVATION_ID))
        .thenAnswer(inv -> List.copyOf(allocationStore));
    when(allocationRepository.findConfirmedPaidTotalsByInstallmentMap(eq(COMPANY_ID), anyList()))
        .thenAnswer(
            inv -> {
              Map<UUID, BigDecimal> map = new HashMap<>();
              for (PaymentAllocation pa : allocationStore) {
                boolean confirmed =
                    paymentStore.stream()
                        .anyMatch(
                            p ->
                                p.getId().equals(pa.getPaymentId())
                                    && p.getStatus() == PaymentStatus.CONFIRMED);
                if (confirmed) {
                  map.merge(pa.getInstallmentId(), pa.getAllocatedAmount(), BigDecimal::add);
                }
              }
              return map;
            });
    org.mockito.Mockito.lenient()
        .when(
            allocationRepository
                .findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(
                    eq(COMPANY_ID), anyCollection()))
        .thenReturn(List.of());
    org.mockito.Mockito.lenient()
        .when(
            balanceAdjustmentRepository.findAllByCompanyIdAndReservationIdOrderByCreatedAtAsc(
                COMPANY_ID, RESERVATION_ID))
        .thenAnswer(inv -> List.copyOf(savedAdjustments));
    org.mockito.Mockito.lenient()
        .when(customerRepository.findByIdAndCompanyId(CUSTOMER_ID, COMPANY_ID))
        .thenReturn(Optional.empty());
    org.mockito.Mockito.lenient()
        .when(
            reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
                COMPANY_ID, RESERVATION_ID))
        .thenReturn(List.of());
    org.mockito.Mockito.lenient()
        .when(
            statusHistoryRepository.findAllByCompanyIdAndReservationIdOrderByChangedAtAscIdAsc(
                COMPANY_ID, RESERVATION_ID))
        .thenReturn(List.of());
  }

  private Reservation makeReservation(String total) {
    Reservation r = new Reservation();
    r.setId(RESERVATION_ID);
    r.setCompanyId(COMPANY_ID);
    r.setCustomerId(CUSTOMER_ID);
    r.setReservationNumber(1);
    r.setTotalAmount(new BigDecimal(total));
    r.setStatus(ReservationStatus.SALLE);
    r.setVersion(0L);
    r.setInstallmentConfigurationMode(InstallmentConfigurationMode.EQUAL);
    return r;
  }

  private ReservationInstallment addInst(
      int number, String amount, LocalDate dueDate, boolean manual, String desc) {
    ReservationInstallment i = new ReservationInstallment();
    i.setId(UUID.randomUUID());
    i.setCompanyId(COMPANY_ID);
    i.setReservationId(RESERVATION_ID);
    i.setInstallmentNumber(number);
    i.setAmount(new BigDecimal(amount));
    i.setOriginalAmount(new BigDecimal(amount));
    i.setDueDate(dueDate);
    i.setManualAmount(manual);
    i.setDescription(desc);
    store.put(i.getId(), i);
    return i;
  }

  private ReservationPayment addPayment(
      UUID installmentId, String amount, PaymentStatus status, String ref) {
    ReservationPayment p = new ReservationPayment();
    p.setId(UUID.randomUUID());
    p.setCompanyId(COMPANY_ID);
    p.setReservationId(RESERVATION_ID);
    p.setReservationInstallmentId(installmentId);
    p.setAmount(new BigDecimal(amount));
    p.setPaymentMethod(PaymentMethod.PIX);
    p.setPaymentDate(Instant.parse("2027-01-12T10:00:00Z"));
    p.setStatus(status);
    p.setTransactionReference(ref);
    paymentStore.add(p);

    if (installmentId != null) {
      PaymentAllocation pa = new PaymentAllocation();
      pa.setId(UUID.randomUUID());
      pa.setCompanyId(COMPANY_ID);
      pa.setPaymentId(p.getId());
      pa.setReservationId(RESERVATION_ID);
      pa.setInstallmentId(installmentId);
      pa.setAllocatedAmount(new BigDecimal(amount));
      pa.setAllocationOrder(1);
      allocationStore.add(pa);
    }
    return p;
  }

  @Test
  void shouldReconfigureWhenAllInstallmentsAreUnpaidEqualAndCustom() {
    Reservation reservation = makeReservation("900.00");
    addInst(1, "300.00", LocalDate.of(2027, 1, 15), false, null);
    addInst(2, "300.00", LocalDate.of(2027, 2, 15), false, null);
    addInst(3, "300.00", LocalDate.of(2027, 3, 15), false, null);
    wireStatefulRepositories(reservation);

    ReservationResponse equalRes =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL,
                2,
                LocalDate.of(2027, 2, 10),
                null,
                10,
                null));

    assertThat(equalRes.installments()).hasSize(2);
    assertThat(equalRes.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(new BigDecimal("450.00"), new BigDecimal("450.00"));
    assertThat(equalRes.outstandingBalance()).isEqualByComparingTo("900.00");

    ReservationResponse customRes =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.CUSTOM,
                3,
                LocalDate.of(2027, 2, 10),
                null,
                10,
                List.of(
                    new ReservationInstallmentInputRequest(
                        new BigDecimal("400.00"), true, LocalDate.of(2027, 2, 10), "Entrada"),
                    new ReservationInstallmentInputRequest(
                        null, false, LocalDate.of(2027, 3, 10), null),
                    new ReservationInstallmentInputRequest(
                        null, false, LocalDate.of(2027, 4, 10), null))));

    assertThat(customRes.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("400.00"), new BigDecimal("250.00"), new BigDecimal("250.00"));
    assertThat(paymentStore).isEmpty();
  }

  @Test
  void shouldPreserveFullyPaidInstallmentUnchangedAndRedistributeOnlyUnpaidBalance() {
    Reservation reservation = makeReservation("900.00");
    ReservationInstallment p1 =
        addInst(1, "300.00", LocalDate.of(2027, 1, 15), true, "Parcela quitada");
    addInst(2, "300.00", LocalDate.of(2027, 2, 15), false, null);
    addInst(3, "300.00", LocalDate.of(2027, 3, 15), false, null);
    ReservationPayment pay1 = addPayment(p1.getId(), "300.00", PaymentStatus.CONFIRMED, "PIX-1");
    wireStatefulRepositories(reservation);

    ReservationResponse result =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL,
                3,
                LocalDate.of(2027, 2, 20),
                null,
                20,
                null));

    assertThat(result.installments()).hasSize(4);
    ReservationInstallmentResponse keptPaid = result.installments().get(0);
    assertThat(keptPaid.id()).isEqualTo(p1.getId());
    assertThat(keptPaid.amount()).isEqualByComparingTo("300.00");
    assertThat(keptPaid.originalAmount()).isEqualByComparingTo("300.00");
    assertThat(keptPaid.dueDate()).isEqualTo(LocalDate.of(2027, 1, 15));
    assertThat(keptPaid.description()).isEqualTo("Parcela quitada");
    assertThat(keptPaid.manualAmount()).isTrue();
    assertThat(keptPaid.status().name()).isEqualTo("PAID");

    // Only R$ 600.00 outstanding is split across 3 new installments of R$ 200.00 each
    assertThat(result.installments().subList(1, 4))
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("200.00"), new BigDecimal("200.00"), new BigDecimal("200.00"));
    assertThat(result.paidAmount()).isEqualByComparingTo("300.00");
    assertThat(result.outstandingBalance()).isEqualByComparingTo("600.00");
    assertThat(paymentStore).containsExactly(pay1);
    verify(paymentRepository, never()).delete(any(ReservationPayment.class));
    verify(paymentRepository, never()).save(any(ReservationPayment.class));
    verify(allocationRepository, never()).deleteAllByCompanyIdAndPaymentId(any(), any());
    verify(allocationRepository, never()).deleteAllByCompanyIdAndReservationId(any(), any());
  }

  @Test
  void shouldHandlePartiallyPaidExampleOriginal300Paid100Redistribute200WithoutDuplicates() {
    Reservation reservation = makeReservation("300.00");
    ReservationInstallment p1 =
        addInst(1, "300.00", LocalDate.of(2027, 1, 15), false, "Parcela única");
    ReservationPayment pay1 = addPayment(p1.getId(), "100.00", PaymentStatus.CONFIRMED, "PIX-PART");
    wireStatefulRepositories(reservation);

    ReservationResponse result =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL,
                2,
                LocalDate.of(2027, 2, 15),
                null,
                15,
                null));

    assertThat(result.installments()).hasSize(3);
    ReservationInstallmentResponse historical = result.installments().get(0);
    assertThat(historical.id()).isEqualTo(p1.getId());
    assertThat(historical.originalAmount()).isEqualByComparingTo("300.00");
    assertThat(historical.amount()).isEqualByComparingTo("100.00");
    assertThat(historical.paidAmount()).isEqualByComparingTo("100.00");
    assertThat(historical.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(historical.dueDate()).isEqualTo(LocalDate.of(2027, 1, 15));
    assertThat(historical.description()).isEqualTo("Parcela única");

    // Only R$ 200.00 outstanding is redistributed into two R$ 100.00 installments
    assertThat(result.installments().subList(1, 3))
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(new BigDecimal("100.00"), new BigDecimal("100.00"));

    BigDecimal totalInstallmentsAmount =
        result.installments().stream()
            .map(ReservationInstallmentResponse::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalOutstanding =
        result.installments().stream()
            .map(ReservationInstallmentResponse::outstandingBalance)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    assertThat(totalInstallmentsAmount).isEqualByComparingTo("300.00");
    assertThat(totalOutstanding).isEqualByComparingTo("200.00");
    assertThat(result.paidAmount().add(result.outstandingBalance()))
        .isEqualByComparingTo(result.totalAmount());
    assertThat(paymentStore).containsExactly(pay1);
    assertThat(allocationStore).hasSize(1);
  }

  @Test
  void shouldRejectModifyingPaidInstallmentsAndFullyPaidSalesAndPropagateFailures() {
    Reservation reservation = makeReservation("300.00");
    ReservationInstallment p1 = addInst(1, "300.00", LocalDate.of(2027, 1, 15), false, null);
    addPayment(p1.getId(), "300.00", PaymentStatus.CONFIRMED, "PIX-FULL");
    wireStatefulRepositories(reservation);

    // Fully paid sale -> 409 Conflict
    assertThatThrownBy(
            () ->
                service.updateInstallmentSchedule(
                    RESERVATION_ID,
                    new UpdateReservationInstallmentScheduleRequest(
                        InstallmentConfigurationMode.EQUAL, 2, null, null, null, null)))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("no outstanding balance");

    // Partial sale attempting to submit paid installment ID -> 409 Conflict
    reservation.setTotalAmount(new BigDecimal("600.00"));
    addInst(2, "300.00", LocalDate.of(2027, 2, 15), false, null);

    assertThatThrownBy(
            () ->
                service.updateInstallmentSchedule(
                    RESERVATION_ID,
                    new UpdateReservationInstallmentScheduleRequest(
                        InstallmentConfigurationMode.CUSTOM,
                        2,
                        null,
                        null,
                        null,
                        List.of(
                            new ReservationInstallmentInputRequest(
                                p1.getId(),
                                new BigDecimal("200.00"),
                                true,
                                LocalDate.of(2027, 2, 15),
                                "Attempted edit"),
                            new ReservationInstallmentInputRequest(
                                null,
                                new BigDecimal("100.00"),
                                true,
                                LocalDate.of(2027, 3, 15),
                                null)))))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("preserved automatically");

    // Invalid custom sum (doesn't match R$ 300.00 outstanding) -> 400 Bad Request, zero saves
    assertThatThrownBy(
            () ->
                service.updateInstallmentSchedule(
                    RESERVATION_ID,
                    new UpdateReservationInstallmentScheduleRequest(
                        InstallmentConfigurationMode.CUSTOM,
                        1,
                        null,
                        null,
                        null,
                        List.of(
                            new ReservationInstallmentInputRequest(
                                new BigDecimal("250.00"),
                                true,
                                LocalDate.of(2027, 2, 15),
                                "Mismatch")))))
        .isInstanceOf(BadRequestException.class);

    verify(installmentRepository, never()).saveAllAndFlush(anyList());
  }

  @Test
  void shouldAcquireReservationLockFirstAndIncrementVersionForConcurrencyControl() {
    Reservation reservation = makeReservation("500.00");
    addInst(1, "200.00", LocalDate.of(2027, 1, 15), false, null);
    addInst(2, "300.00", LocalDate.of(2027, 2, 15), false, null);
    wireStatefulRepositories(reservation);

    long versionBefore = reservation.getVersion();
    service.updateInstallmentSchedule(
        RESERVATION_ID,
        new UpdateReservationInstallmentScheduleRequest(
            InstallmentConfigurationMode.EQUAL, 2, LocalDate.of(2027, 3, 1), null, 1, null));

    InOrder order = inOrder(reservationRepository, installmentRepository);
    order.verify(reservationRepository).findByIdAndCompanyIdForUpdate(RESERVATION_ID, COMPANY_ID);
    order
        .verify(installmentRepository)
        .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(COMPANY_ID, RESERVATION_ID);
    order.verify(installmentRepository).saveAllAndFlush(anyList());
    order.verify(reservationRepository).saveAndFlush(reservation);
    assertThat(reservation.getVersion()).isEqualTo(versionBefore + 1L);
  }

  @Test
  void shouldHandleMonetaryRoundingWithoutCreatingOrLosingAnyCents() {
    Reservation reservation = makeReservation("100.00");
    ReservationInstallment p1 = addInst(1, "33.33", LocalDate.of(2027, 1, 15), false, null);
    addInst(2, "66.67", LocalDate.of(2027, 2, 15), false, null);
    addPayment(p1.getId(), "33.33", PaymentStatus.CONFIRMED, "PIX-ROUND");
    wireStatefulRepositories(reservation);

    ReservationResponse res1 =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL, 3, LocalDate.of(2027, 2, 15), null, 15, null));

    // Outstanding = 66.67 split across 3 with final-installment rounding -> 22.22, 22.22, 22.23
    assertThat(res1.installments().subList(1, 4))
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("22.22"), new BigDecimal("22.22"), new BigDecimal("22.23"));

    // Custom fractional remainder on 100.00 - 33.33 = 66.67 (e.g. manual 0.01 + 3 auto)
    ReservationResponse res2 =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.CUSTOM,
                4,
                LocalDate.of(2027, 2, 15),
                null,
                15,
                List.of(
                    new ReservationInstallmentInputRequest(
                        new BigDecimal("0.01"), true, LocalDate.of(2027, 2, 15), "Min"),
                    new ReservationInstallmentInputRequest(null, false, null, null),
                    new ReservationInstallmentInputRequest(null, false, null, null),
                    new ReservationInstallmentInputRequest(null, false, null, null))));

    BigDecimal newSum =
        res2.installments().subList(1, 5).stream()
            .map(ReservationInstallmentResponse::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    assertThat(newSum).isEqualByComparingTo("66.67");
  }

  @Test
  void shouldHandleMixtureOfOutOfOrderPaidPartiallyPaidUnpaidWithCancelledHistoryAndUnassignedPayments() {
    Reservation reservation = makeReservation("1200.00");
    // #1: Unpaid with a CANCELLED payment record (must be reused, never deleted)
    ReservationInstallment i1 = addInst(1, "300.00", LocalDate.of(2027, 1, 15), false, null);
    addPayment(i1.getId(), "100.00", PaymentStatus.CANCELLED, "PIX-CANC");
    // #2: Fully paid (out of order after unpaid #1)
    ReservationInstallment i2 = addInst(2, "300.00", LocalDate.of(2027, 2, 15), false, "Quitada");
    addPayment(i2.getId(), "300.00", PaymentStatus.CONFIRMED, "PIX-FULL");
    // #3: Partially paid (R$ 100 paid, R$ 200 unpaid)
    ReservationInstallment i3 = addInst(3, "300.00", LocalDate.of(2027, 3, 15), false, "Parcial");
    addPayment(i3.getId(), "100.00", PaymentStatus.CONFIRMED, "PIX-PART");
    // #4: Free unpaid (with an obsolete balance adjustment referencing it)
    ReservationInstallment i4 = addInst(4, "300.00", LocalDate.of(2027, 4, 15), false, null);
    InstallmentBalanceAdjustment adj = new InstallmentBalanceAdjustment();
    adj.setId(UUID.randomUUID());
    adj.setCompanyId(COMPANY_ID);
    adj.setReservationId(RESERVATION_ID);
    adj.setSourceInstallmentId(i3.getId());
    adj.setTargetInstallmentId(i4.getId());
    adj.setAmount(new BigDecimal("50.00"));
    adj.setStrategy(RemainingBalanceStrategy.NEXT_INSTALLMENT);
    savedAdjustments.add(adj);
    // Unassigned confirmed payment of R$ 50.00
    addPayment(null, "50.00", PaymentStatus.CONFIRMED, "PIX-AVULSO");

    wireStatefulRepositories(reservation);

    // Total confirmed payments = 300 + 100 + 50 = 450.00
    // Total outstanding balance = 1200 - 450 = 750.00
    // Reconfigure into 1 new installment so unpaid row i1 (cancelled history) is reused while
    // free unpaid row i4 (referenced only by obsolete balance adjustment adj) is deleted.
    ReservationResponse res =
        service.updateInstallmentSchedule(
            RESERVATION_ID,
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL,
                1,
                LocalDate.of(2027, 5, 10),
                null,
                10,
                null));

    assertThat(res.installments()).hasSize(3);
    // Preserved rows re-indexed 1..2
    assertThat(res.installments().get(0).id()).isEqualTo(i2.getId());
    assertThat(res.installments().get(0).installmentNumber()).isEqualTo(1);
    assertThat(res.installments().get(0).amount()).isEqualByComparingTo("300.00");
    assertThat(res.installments().get(0).dueDate()).isEqualTo(LocalDate.of(2027, 2, 15));

    assertThat(res.installments().get(1).id()).isEqualTo(i3.getId());
    assertThat(res.installments().get(1).installmentNumber()).isEqualTo(2);
    assertThat(res.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(res.installments().get(1).originalAmount()).isEqualByComparingTo("300.00");
    assertThat(res.installments().get(1).dueDate()).isEqualTo(LocalDate.of(2027, 3, 15));

    // Reused cancelled-history installment #i1 preserved in the new schedule; free unpaid #i4 deleted
    assertThat(res.installments().get(2).id()).isEqualTo(i1.getId());
    assertThat(res.installments().get(2).installmentNumber()).isEqualTo(3);
    assertThat(res.installments().get(2).amount()).isEqualByComparingTo("750.00");
    assertThat(store).doesNotContainKey(i4.getId());
    assertThat(res.paidAmount()).isEqualByComparingTo("450.00");
    assertThat(res.outstandingBalance()).isEqualByComparingTo("750.00");
    assertThat(res.paidAmount().add(res.outstandingBalance()))
        .isEqualByComparingTo(res.totalAmount());
    assertThat(paymentStore).hasSize(4); // 1 cancelled + 3 confirmed untouched
    verify(balanceAdjustmentRepository).deleteAll(List.of(adj));
  }
}
