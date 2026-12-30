package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.InstallmentCalculationService;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.payment.entity.PaymentAllocation;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.repository.InstallmentBalanceAdjustmentRepository;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentAllocationService;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentInputRequest;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationInstallmentScheduleRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationItem;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.entity.ReservationStatusHistory;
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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DownPaymentAndRemainingInstallmentsServiceTest {

  private static final UUID COMPANY_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID CUSTOMER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");
  private static final UUID PRODUCT_ID = UUID.fromString("10000000-0000-0000-0000-000000000003");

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

  private Map<UUID, Reservation> reservations;
  private Map<UUID, ReservationInstallment> installments;
  private List<ReservationPayment> payments;
  private List<PaymentAllocation> allocations;
  private List<ReservationItem> items;

  @BeforeEach
  void setUp() {
    reservations = new LinkedHashMap<>();
    installments = new LinkedHashMap<>();
    payments = new ArrayList<>();
    allocations = new ArrayList<>();
    items = new ArrayList<>();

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

    Company company = new Company();
    company.setId(COMPANY_ID);
    Customer customer = new Customer();
    customer.setId(CUSTOMER_ID);
    customer.setCompanyId(COMPANY_ID);
    customer.setName("Maria Cliente");
    customer.setCpf("52998224725");
    Product product = new Product();
    product.setId(PRODUCT_ID);
    product.setCompanyId(COMPANY_ID);
    product.setName("Calopsita");
    product.setQuantity(20);
    product.setPrice(new BigDecimal("1000.00"));

    lenient().when(tenantAccessGuard.requireTenantId()).thenReturn(COMPANY_ID);
    lenient().when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
    lenient()
        .when(customerRepository.findByIdAndCompanyIdAndDeletedAtIsNull(CUSTOMER_ID, COMPANY_ID))
        .thenReturn(Optional.of(customer));
    lenient()
        .when(customerRepository.findByIdAndCompanyId(CUSTOMER_ID, COMPANY_ID))
        .thenReturn(Optional.of(customer));
    lenient()
        .when(productRepository.findAllByIdInAndCompanyIdAndDeletedAtIsNull(anyCollection(), eq(COMPANY_ID)))
        .thenReturn(List.of(product));
    lenient().when(reservationRepository.findMaxReservationNumberByCompanyId(COMPANY_ID)).thenReturn(0);
    lenient()
        .when(reservationRepository.saveAndFlush(any(Reservation.class)))
        .thenAnswer(
            inv -> {
              Reservation r = inv.getArgument(0);
              if (r.getId() == null) r.setId(UUID.randomUUID());
              reservations.put(r.getId(), r);
              return r;
            });
    lenient()
        .when(reservationRepository.save(any(Reservation.class)))
        .thenAnswer(
            inv -> {
              Reservation r = inv.getArgument(0);
              if (r.getId() == null) r.setId(UUID.randomUUID());
              reservations.put(r.getId(), r);
              return r;
            });
    lenient()
        .when(reservationRepository.findByIdAndCompanyIdForUpdate(any(UUID.class), eq(COMPANY_ID)))
        .thenAnswer(inv -> Optional.ofNullable(reservations.get(inv.getArgument(0))));
    lenient()
        .when(reservationRepository.findByCompanyIdAndClientRequestId(eq(COMPANY_ID), any(String.class)))
        .thenAnswer(
            inv -> {
              String reqId = inv.getArgument(1);
              return reservations.values().stream()
                  .filter(r -> reqId.equals(r.getClientRequestId()))
                  .findFirst();
            });
    lenient()
        .when(reservationItemRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<ReservationItem> list = inv.getArgument(0);
              for (ReservationItem it : list) {
                if (it.getId() == null) it.setId(UUID.randomUUID());
              }
              items.addAll(list);
              return list;
            });
    lenient()
        .when(reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(eq(COMPANY_ID), any(UUID.class)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return items.stream().filter(it -> rid.equals(it.getReservationId())).toList();
            });
    lenient()
        .when(installmentRepository.saveAllAndFlush(anyList()))
        .thenAnswer(
            inv -> {
              List<ReservationInstallment> list = inv.getArgument(0);
              for (ReservationInstallment i : list) {
                if (i.getId() == null) i.setId(UUID.randomUUID());
                installments.put(i.getId(), i);
              }
              return list;
            });
    lenient()
        .when(installmentRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<ReservationInstallment> list = inv.getArgument(0);
              for (ReservationInstallment i : list) {
                if (i.getId() == null) i.setId(UUID.randomUUID());
                installments.put(i.getId(), i);
              }
              return list;
            });
    lenient()
        .doAnswer(
            inv -> {
              Iterable<ReservationInstallment> toDel = inv.getArgument(0);
              for (ReservationInstallment i : toDel) {
                installments.remove(i.getId());
              }
              return null;
            })
        .when(installmentRepository)
        .deleteAll(anyCollection());
    lenient()
        .when(installmentRepository.findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(eq(COMPANY_ID), any(UUID.class)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return installments.values().stream()
                  .filter(i -> rid.equals(i.getReservationId()))
                  .sorted(Comparator.comparingInt(ReservationInstallment::getInstallmentNumber))
                  .toList();
            });
    lenient()
        .when(paymentRepository.saveAndFlush(any(ReservationPayment.class)))
        .thenAnswer(
            inv -> {
              ReservationPayment p = inv.getArgument(0);
              if (p.getId() == null) p.setId(UUID.randomUUID());
              payments.add(p);
              return p;
            });
    lenient()
        .when(paymentRepository.findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(eq(COMPANY_ID), any(UUID.class)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return payments.stream().filter(p -> rid.equals(p.getReservationId())).toList();
            });
    lenient()
        .when(paymentRepository.sumConfirmedAmountByCompanyIdAndReservationId(eq(COMPANY_ID), any(UUID.class)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return payments.stream()
                  .filter(p -> rid.equals(p.getReservationId()) && p.getStatus() == PaymentStatus.CONFIRMED)
                  .map(ReservationPayment::getAmount)
                  .reduce(BigDecimal.ZERO, BigDecimal::add);
            });
    lenient()
        .when(paymentRepository.existsByCompanyIdAndReservationIdAndDownPaymentTrueAndStatus(eq(COMPANY_ID), any(UUID.class), eq(PaymentStatus.CONFIRMED)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return payments.stream()
                  .anyMatch(p -> rid.equals(p.getReservationId()) && p.isDownPayment() && p.getStatus() == PaymentStatus.CONFIRMED);
            });
    lenient()
        .when(paymentRepository.findFirstByCompanyIdAndReservationIdAndDownPaymentTrueAndStatusOrderByCreatedAtAsc(eq(COMPANY_ID), any(UUID.class), eq(PaymentStatus.CONFIRMED)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return payments.stream()
                  .filter(p -> rid.equals(p.getReservationId()) && p.isDownPayment() && p.getStatus() == PaymentStatus.CONFIRMED)
                  .findFirst();
            });
    lenient()
        .when(allocationRepository.findAllByCompanyIdAndReservationId(eq(COMPANY_ID), any(UUID.class)))
        .thenAnswer(
            inv -> {
              UUID rid = inv.getArgument(1);
              return allocations.stream().filter(a -> rid.equals(a.getReservationId())).toList();
            });
    lenient()
        .when(allocationRepository.findConfirmedPaidTotalsByInstallmentMap(eq(COMPANY_ID), anyList()))
        .thenAnswer(
            inv -> {
              Map<UUID, BigDecimal> map = new HashMap<>();
              for (PaymentAllocation pa : allocations) {
                boolean confirmed =
                    payments.stream()
                        .anyMatch(p -> p.getId().equals(pa.getPaymentId()) && p.getStatus() == PaymentStatus.CONFIRMED);
                if (confirmed) {
                  map.merge(pa.getInstallmentId(), pa.getAllocatedAmount(), BigDecimal::add);
                }
              }
              return map;
            });
    lenient()
        .when(allocationRepository.findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(eq(COMPANY_ID), anyCollection()))
        .thenReturn(List.of());
    lenient()
        .when(balanceAdjustmentRepository.findAllByCompanyIdAndReservationIdOrderByCreatedAtAsc(eq(COMPANY_ID), any(UUID.class)))
        .thenReturn(List.of());
    lenient()
        .when(statusHistoryRepository.save(any(ReservationStatusHistory.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    lenient()
        .when(statusHistoryRepository.findAllByCompanyIdAndReservationIdOrderByChangedAtAscIdAsc(eq(COMPANY_ID), any(UUID.class)))
        .thenReturn(List.of());
  }

  @Test
  void shouldCreateSaleWithoutDownPaymentAndWithZeroDownPayment() {
    CreateReservationRequest withoutDp =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.parse("2027-01-10T12:00:00Z"),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            4,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE);

    ReservationResponse r1 = service.createReservation(withoutDp);
    assertThat(r1.payments()).isEmpty();
    assertThat(r1.paidAmount()).isEqualByComparingTo("0.00");
    assertThat(r1.outstandingBalance()).isEqualByComparingTo("1000.00");
    assertThat(r1.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("250.00"),
            new BigDecimal("250.00"),
            new BigDecimal("250.00"),
            new BigDecimal("250.00"));

    CreateReservationRequest zeroDp =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.parse("2027-01-10T12:00:00Z"),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            2,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            BigDecimal.ZERO,
            null,
            null,
            null,
            null,
            null);

    ReservationResponse r2 = service.createReservation(zeroDp);
    assertThat(r2.payments()).isEmpty();
    assertThat(r2.installments()).hasSize(2);
    assertThat(r2.outstandingBalance()).isEqualByComparingTo("1000.00");
  }

  @Test
  void shouldCreateSaleWithPartialDownPaymentExample1000Minus300Split4x175() {
    Instant dpDate = Instant.parse("2027-01-10T14:30:00Z");
    CreateReservationRequest req =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            dpDate,
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            "Venda com entrada",
            4,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("300.00"),
            PaymentMethod.PIX,
            dpDate,
            "PIX-ENT-1",
            "Entrada inicial",
            "idem-1000-300");

    ReservationResponse res = service.createReservation(req);

    assertThat(res.totalAmount()).isEqualByComparingTo("1000.00");
    assertThat(res.paidAmount()).isEqualByComparingTo("300.00");
    assertThat(res.outstandingBalance()).isEqualByComparingTo("700.00");
    assertThat(res.payments()).hasSize(1);
    assertThat(res.payments().getFirst().amount()).isEqualByComparingTo("300.00");
    assertThat(res.payments().getFirst().paymentMethod()).isEqualTo(PaymentMethod.PIX);
    assertThat(res.payments().getFirst().paymentDate()).isEqualTo(dpDate);
    assertThat(res.payments().getFirst().downPayment()).isTrue();
    assertThat(res.payments().getFirst().status()).isEqualTo(PaymentStatus.CONFIRMED);
    assertThat(res.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("175.00"),
            new BigDecimal("175.00"),
            new BigDecimal("175.00"),
            new BigDecimal("175.00"));

    // Idempotent retry with same clientRequestId returns existing sale without duplicating payment
    ReservationResponse retried = service.createReservation(req);
    assertThat(retried.id()).isEqualTo(res.id());
    assertThat(payments).hasSize(1);
    assertThat(reservations).hasSize(1);
  }

  @Test
  void shouldAssignRoundingDifferenceToFinalInstallmentAndRespectDay31Clamping() {
    CreateReservationRequest req =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.parse("2027-01-10T12:00:00Z"),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            3,
            LocalDate.of(2027, 1, 31),
            null,
            31,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("300.00"),
            PaymentMethod.CASH,
            Instant.parse("2027-01-10T12:00:00Z"),
            null,
            null,
            null);

    ReservationResponse res = service.createReservation(req);

    // 700.00 / 3 -> 233.33, 233.33, 233.34 (final installment absorbs rounding difference)
    assertThat(res.installments())
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(
            new BigDecimal("233.33"),
            new BigDecimal("233.33"),
            new BigDecimal("233.34"));
    assertThat(res.installments())
        .extracting(ReservationInstallmentResponse::dueDate)
        .containsExactly(
            LocalDate.of(2027, 1, 31),
            LocalDate.of(2027, 2, 28),
            LocalDate.of(2027, 3, 31));
    BigDecimal sum =
        res.installments().stream()
            .map(ReservationInstallmentResponse::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(sum.add(res.paidAmount())).isEqualByComparingTo(res.totalAmount());
  }

  @Test
  void shouldMarkFullyPaidWhenDownPaymentEqualsTotalAndGenerateNoInstallments() {
    CreateReservationRequest req =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.parse("2027-01-10T12:00:00Z"),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            4,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("1000.00"),
            PaymentMethod.BANK_TRANSFER,
            Instant.parse("2027-01-10T12:00:00Z"),
            null,
            null,
            null);

    ReservationResponse res = service.createReservation(req);
    assertThat(res.installments()).isEmpty();
    assertThat(res.paidAmount()).isEqualByComparingTo("1000.00");
    assertThat(res.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(res.financialStatus().name()).isEqualTo("PAID");
    assertThat(res.payments()).hasSize(1);
    assertThat(res.payments().getFirst().downPayment()).isTrue();
  }

  @Test
  void shouldRejectNegativeDownPaymentOverpaymentAndMissingPaymentMethod() {
    CreateReservationRequest negativeDp =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.now(),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            2,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("-50.00"),
            PaymentMethod.PIX,
            null,
            null,
            null,
            null);
    assertThatThrownBy(() -> service.createReservation(negativeDp))
        .isInstanceOf(BadRequestException.class);

    CreateReservationRequest exceedsTotal =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.now(),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            2,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("1000.01"),
            PaymentMethod.PIX,
            null,
            null,
            null,
            null);
    assertThatThrownBy(() -> service.createReservation(exceedsTotal))
        .isInstanceOf(BadRequestException.class);

    CreateReservationRequest missingMethod =
        new CreateReservationRequest(
            CUSTOMER_ID,
            List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
            Instant.now(),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            null,
            2,
            LocalDate.of(2027, 2, 15),
            null,
            15,
            ReservationStatus.SALLE,
            InstallmentConfigurationMode.EQUAL,
            null,
            new BigDecimal("200.00"),
            null,
            null,
            null,
            null,
            null);
    assertThatThrownBy(() -> service.createReservation(missingMethod))
        .isInstanceOf(BadRequestException.class);

    verify(paymentRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldNotDuplicateDownPaymentWhenEditingOrReconfiguringAndPreservePaidInstallments() {
    ReservationResponse created =
        service.createReservation(
            new CreateReservationRequest(
                CUSTOMER_ID,
                List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
                Instant.parse("2027-01-10T12:00:00Z"),
                null,
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                null,
                2,
                LocalDate.of(2027, 2, 15),
                null,
                15,
                ReservationStatus.SALLE,
                InstallmentConfigurationMode.EQUAL,
                null,
                new BigDecimal("300.00"),
                PaymentMethod.PIX,
                Instant.parse("2027-01-10T12:00:00Z"),
                null,
                null,
                null));

    // Edit with SAME down payment amount -> idempotent, ZERO duplicate payments
    ReservationResponse afterEdit =
        service.updateReservation(
            created.id(),
            new UpdateReservationRequest(
                LocalDate.of(2027, 3, 1),
                new BigDecimal("1000.00"),
                "Observação atualizada",
                new BigDecimal("300.00"),
                PaymentMethod.PIX,
                Instant.parse("2027-01-10T12:00:00Z"),
                null,
                null,
                null));
    assertThat(afterEdit.payments()).hasSize(1);

    // Edit with DIFFERENT down payment amount -> 409 Conflict
    assertThatThrownBy(
            () ->
                service.updateReservation(
                    created.id(),
                    new UpdateReservationRequest(
                        null,
                        new BigDecimal("1000.00"),
                        null,
                        new BigDecimal("400.00"),
                        PaymentMethod.PIX,
                        null,
                        null,
                        null,
                        null)))
        .isInstanceOf(ConflictException.class);

    // Record full payment on installment #1 (350.00) and partial payment (100.00) on installment #2 (350.00)
    UUID i1Id = created.installments().get(0).id();
    UUID i2Id = created.installments().get(1).id();

    ReservationPayment pay1 = new ReservationPayment();
    pay1.setId(UUID.randomUUID());
    pay1.setCompanyId(COMPANY_ID);
    pay1.setReservationId(created.id());
    pay1.setReservationInstallmentId(i1Id);
    pay1.setAmount(new BigDecimal("350.00"));
    pay1.setStatus(PaymentStatus.CONFIRMED);
    pay1.setPaymentMethod(PaymentMethod.CASH);
    pay1.setPaymentDate(Instant.parse("2027-02-15T12:00:00Z"));
    payments.add(pay1);
    PaymentAllocation a1 = new PaymentAllocation();
    a1.setId(UUID.randomUUID());
    a1.setCompanyId(COMPANY_ID);
    a1.setPaymentId(pay1.getId());
    a1.setReservationId(created.id());
    a1.setInstallmentId(i1Id);
    a1.setAllocatedAmount(new BigDecimal("350.00"));
    a1.setAllocationOrder(1);
    allocations.add(a1);

    ReservationPayment pay2 = new ReservationPayment();
    pay2.setId(UUID.randomUUID());
    pay2.setCompanyId(COMPANY_ID);
    pay2.setReservationId(created.id());
    pay2.setReservationInstallmentId(i2Id);
    pay2.setAmount(new BigDecimal("100.00"));
    pay2.setStatus(PaymentStatus.CONFIRMED);
    pay2.setPaymentMethod(PaymentMethod.DEBIT_CARD);
    pay2.setPaymentDate(Instant.parse("2027-03-15T12:00:00Z"));
    payments.add(pay2);
    PaymentAllocation a2 = new PaymentAllocation();
    a2.setId(UUID.randomUUID());
    a2.setCompanyId(COMPANY_ID);
    a2.setPaymentId(pay2.getId());
    a2.setReservationId(created.id());
    a2.setInstallmentId(i2Id);
    a2.setAllocatedAmount(new BigDecimal("100.00"));
    a2.setAllocationOrder(1);
    allocations.add(a2);

    // Reconfigure remaining balance (1000 - 300 - 350 - 100 = 250.00) into 2 installments (125.00 x 2)
    ReservationResponse reconf =
        service.updateInstallmentSchedule(
            created.id(),
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL, 2, LocalDate.of(2027, 4, 15), null, 15, null));

    assertThat(reconf.paidAmount()).isEqualByComparingTo("750.00");
    assertThat(reconf.outstandingBalance()).isEqualByComparingTo("250.00");
    assertThat(reconf.payments()).hasSize(3);
    assertThat(reconf.installments()).hasSize(4);
    assertThat(reconf.installments().get(0).id()).isEqualTo(i1Id);
    assertThat(reconf.installments().get(0).amount()).isEqualByComparingTo("350.00");
    assertThat(reconf.installments().get(1).id()).isEqualTo(i2Id);
    assertThat(reconf.installments().get(1).originalAmount()).isEqualByComparingTo("350.00");
    assertThat(reconf.installments().get(1).amount()).isEqualByComparingTo("100.00");
    assertThat(reconf.installments().subList(2, 4))
        .extracting(ReservationInstallmentResponse::amount)
        .containsExactly(new BigDecimal("125.00"), new BigDecimal("125.00"));
  }

  @Test
  void shouldSupportOptionalDownPaymentDuringReconfigurationSettlingFullRemainingBalance() {
    ReservationResponse created =
        service.createReservation(
            new CreateReservationRequest(
                CUSTOMER_ID,
                List.of(new CreateReservationItemRequest(PRODUCT_ID, 1)),
                Instant.parse("2027-01-10T12:00:00Z"),
                null,
                new BigDecimal("600.00"),
                BigDecimal.ZERO,
                null,
                3,
                LocalDate.of(2027, 2, 15),
                null,
                15,
                ReservationStatus.SALLE));

    ReservationResponse settled =
        service.updateInstallmentSchedule(
            created.id(),
            new UpdateReservationInstallmentScheduleRequest(
                InstallmentConfigurationMode.EQUAL,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal("600.00"),
                PaymentMethod.PIX,
                Instant.parse("2027-01-11T10:00:00Z"),
                "PIX-FULL",
                "Quitação na entrada"));

    assertThat(settled.installments()).isEmpty();
    assertThat(settled.paidAmount()).isEqualByComparingTo("600.00");
    assertThat(settled.outstandingBalance()).isEqualByComparingTo("0.00");
    assertThat(settled.financialStatus().name()).isEqualTo("PAID");
    assertThat(settled.payments()).hasSize(1);
    assertThat(settled.payments().getFirst().downPayment()).isTrue();
  }
}
