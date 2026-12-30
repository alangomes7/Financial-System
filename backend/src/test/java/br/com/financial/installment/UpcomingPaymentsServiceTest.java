package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.dto.UpcomingPaymentItemResponse;
import br.com.financial.installment.dto.UpcomingPaymentsPageResponse;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import br.com.financial.installment.mapper.InstallmentMapper;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.InstallmentService;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationOrigin;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpcomingPaymentsServiceTest {

  private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
  // 2026-12-16T01:30:00Z == 2026-12-15T22:30:00-03:00 (America/Sao_Paulo)
  private static final Instant BOUNDARY_INSTANT = Instant.parse("2026-12-16T01:30:00Z");
  private static final LocalDate SAO_PAULO_TODAY = LocalDate.of(2026, 12, 15);

  private ReservationInstallmentRepository installmentRepository;
  private ReservationRepository reservationRepository;
  private PaymentAllocationRepository paymentAllocationRepository;
  private CustomerRepository customerRepository;
  private CompanySettingsService companySettingsService;
  private TenantAccessGuard tenantAccessGuard;
  private InstallmentService installmentService;

  @BeforeEach
  void setUp() {
    installmentRepository = mock(ReservationInstallmentRepository.class);
    reservationRepository = mock(ReservationRepository.class);
    paymentAllocationRepository = mock(PaymentAllocationRepository.class);
    customerRepository = mock(CustomerRepository.class);
    companySettingsService = mock(CompanySettingsService.class);
    tenantAccessGuard = mock(TenantAccessGuard.class);

    CompanySettings settings = new CompanySettings();
    settings.setCompanyId(COMPANY_ID);
    settings.setTimezone("America/Sao_Paulo");

    when(tenantAccessGuard.requireTenantId()).thenReturn(COMPANY_ID);
    when(companySettingsService.resolveSettingsOrDefault(COMPANY_ID)).thenReturn(settings);
    when(companySettingsService.resolveZoneId(settings)).thenReturn(SAO_PAULO);

    Clock fixedClock = Clock.fixed(BOUNDARY_INSTANT, ZoneOffset.UTC);
    installmentService =
        new InstallmentService(
            installmentRepository,
            reservationRepository,
            paymentAllocationRepository,
            customerRepository,
            companySettingsService,
            new FinancialStatusService(),
            new InstallmentMapper(),
            tenantAccessGuard,
            fixedClock);
  }

  @Test
  void shouldRespectCompanyTimezoneExcludePaidAndAvoidNPlusOne() {
    Customer maria = customer("Maria Silva", "+55 (11) 99999-0001");
    Customer joao = customer("Joao Souza", "(21) 98888-0002");

    Reservation res1 = reservation(maria.getId(), 1, "Venda Canario", ReservationStatus.SALLE);
    Reservation res2 = reservation(joao.getId(), 2, "Reserva Arara", ReservationStatus.CONFIRMED);

    ReservationInstallment paidInst =
        installment(res1.getId(), 1, "100.00", "100.00", SAO_PAULO_TODAY.minusDays(5));
    ReservationInstallment overdueInst =
        installment(res1.getId(), 2, "100.10", "120.00", SAO_PAULO_TODAY.minusDays(2));
    ReservationInstallment dueTodayInst =
        installment(res1.getId(), 3, "50.00", "50.00", SAO_PAULO_TODAY);
    ReservationInstallment partialUpcomingInst =
        installment(res2.getId(), 1, "200.00", "200.00", SAO_PAULO_TODAY.plusDays(10));
    ReservationInstallment upcomingNoDate =
        installment(res2.getId(), 2, "75.25", "75.25", null);

    when(reservationRepository.findAllByCompanyIdAndStatusNot(COMPANY_ID, ReservationStatus.CANCELLED))
        .thenReturn(List.of(res1, res2));
    when(installmentRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                eq(COMPANY_ID), any()))
        .thenReturn(List.of(paidInst, overdueInst, dueTodayInst, partialUpcomingInst, upcomingNoDate));
    when(paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(eq(COMPANY_ID), any()))
        .thenReturn(
            Map.of(
                paidInst.getId(), new BigDecimal("100.00"),
                overdueInst.getId(), new BigDecimal("33.37"),
                partialUpcomingInst.getId(), new BigDecimal("50.00")));
    when(customerRepository.findAllByIdInAndCompanyId(any(), eq(COMPANY_ID)))
        .thenReturn(List.of(maria, joao));

    UpcomingPaymentsPageResponse response =
        installmentService.listUpcomingPayments(null, null, null, "asc", 0, 10);

    // Paid installment excluded -> 4 outstanding items remain
    assertThat(response.totalElements()).isEqualTo(4);
    assertThat(response.totalPages()).isEqualTo(1);
    assertThat(response.items()).hasSize(4);

    // Sorted by dueDate ASC with nulls last
    assertThat(response.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(
            overdueInst.getId(),
            dueTodayInst.getId(),
            partialUpcomingInst.getId(),
            upcomingNoDate.getId());

    // Timezone boundary: 2026-12-16T01:30Z is still 2026-12-15 in America/Sao_Paulo
    UpcomingPaymentItemResponse dueTodayItem = response.items().get(1);
    assertThat(dueTodayItem.paymentStatus()).isEqualTo(UpcomingPaymentStatus.DUE_TODAY);
    assertThat(dueTodayItem.dueToday()).isTrue();
    assertThat(dueTodayItem.overdue()).isFalse();

    UpcomingPaymentItemResponse overdueItem = response.items().get(0);
    assertThat(overdueItem.paymentStatus()).isEqualTo(UpcomingPaymentStatus.OVERDUE);
    assertThat(overdueItem.partiallyPaid()).isTrue();
    assertThat(overdueItem.daysOverdue()).isEqualTo(2L);
    assertThat(overdueItem.originalAmount()).isEqualByComparingTo("120.00");
    assertThat(overdueItem.amount()).isEqualByComparingTo("100.10");
    assertThat(overdueItem.paidAmount()).isEqualByComparingTo("33.37");
    assertThat(overdueItem.outstandingBalance()).isEqualByComparingTo("66.73");
    assertThat(overdueItem.totalInstallments()).isEqualTo(3);

    // BigDecimal summary totals: 66.73 + 50.00 + 150.00 + 75.25 = 341.98
    assertThat(response.totalOutstandingAmount()).isEqualByComparingTo("341.98");
    assertThat(response.overdueCount()).isEqualTo(1);
    assertThat(response.dueTodayCount()).isEqualTo(1);
    assertThat(response.upcomingCount()).isEqualTo(1);
    assertThat(response.partiallyPaidCount()).isEqualTo(2);

    // Verify single batched repository calls (zero N+1)
    verify(reservationRepository, times(1))
        .findAllByCompanyIdAndStatusNot(COMPANY_ID, ReservationStatus.CANCELLED);
    verify(installmentRepository, times(1))
        .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
            eq(COMPANY_ID), any());
    verify(paymentAllocationRepository, times(1))
        .findConfirmedPaidTotalsByInstallmentMap(eq(COMPANY_ID), any());
    verify(customerRepository, times(1)).findAllByIdInAndCompanyId(any(), eq(COMPANY_ID));
  }

  @Test
  void shouldFilterSearchSortDescAndPaginate() {
    Customer maria = customer("Maria Silva", "11999990001");
    Reservation res = reservation(maria.getId(), 12, "Lote Especial", ReservationStatus.SALLE);
    ReservationInstallment i1 =
        installment(res.getId(), 1, "100.00", "100.00", SAO_PAULO_TODAY.minusDays(1));
    ReservationInstallment i2 =
        installment(res.getId(), 2, "100.00", "100.00", SAO_PAULO_TODAY);
    ReservationInstallment i3 =
        installment(res.getId(), 3, "100.00", "100.00", SAO_PAULO_TODAY.plusDays(5));

    when(reservationRepository.findAllByCompanyIdAndCustomerIdAndStatusNot(
            COMPANY_ID, maria.getId(), ReservationStatus.CANCELLED))
        .thenReturn(List.of(res));
    when(installmentRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                eq(COMPANY_ID), any()))
        .thenReturn(List.of(i1, i2, i3));
    when(paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(eq(COMPANY_ID), any()))
        .thenReturn(Map.of());
    when(customerRepository.findAllByIdInAndCompanyId(any(), eq(COMPANY_ID)))
        .thenReturn(List.of(maria));

    UpcomingPaymentsPageResponse page0 =
        installmentService.listUpcomingPayments(maria.getId(), null, "#012", "desc", 0, 2);
    assertThat(page0.totalElements()).isEqualTo(3);
    assertThat(page0.totalPages()).isEqualTo(2);
    assertThat(page0.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(i3.getId(), i2.getId());

    UpcomingPaymentsPageResponse page1 =
        installmentService.listUpcomingPayments(maria.getId(), null, "venda #012", "desc", 1, 2);
    assertThat(page1.items())
        .extracting(UpcomingPaymentItemResponse::installmentId)
        .containsExactly(i1.getId());

    UpcomingPaymentsPageResponse paidFilter =
        installmentService.listUpcomingPayments(
            maria.getId(), UpcomingPaymentStatus.PAID, null, "asc", 0, 10);
    assertThat(paidFilter.totalElements()).isZero();
    assertThat(paidFilter.items()).isEmpty();
  }

  @Test
  void shouldReturnEmptyPageWhenNoActiveReservationsOrRejectInvalidParams() {
    when(reservationRepository.findAllByCompanyIdAndStatusNot(COMPANY_ID, ReservationStatus.CANCELLED))
        .thenReturn(List.of());

    UpcomingPaymentsPageResponse empty =
        installmentService.listUpcomingPayments(null, null, null, "asc", 0, 10);
    assertThat(empty.totalElements()).isZero();
    assertThat(empty.totalPages()).isZero();
    assertThat(empty.items()).isEmpty();
    assertThat(empty.totalOutstandingAmount()).isEqualByComparingTo("0.00");

    assertThatThrownBy(
            () -> installmentService.listUpcomingPayments(null, null, null, "asc", -1, 10))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> installmentService.listUpcomingPayments(null, null, null, "asc", 0, 0))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> installmentService.listUpcomingPayments(null, null, null, "asc", 0, 101))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> installmentService.listUpcomingPayments(null, null, null, "invalid", 0, 10))
        .isInstanceOf(BadRequestException.class);
  }

  private static Customer customer(String name, String whatsapp) {
    Customer c = new Customer();
    c.setId(UUID.randomUUID());
    c.setCompanyId(COMPANY_ID);
    c.setName(name);
    c.setWhatsapp(whatsapp);
    return c;
  }

  private static Reservation reservation(
      UUID customerId, int number, String saleName, ReservationStatus status) {
    Reservation r = new Reservation();
    r.setId(UUID.randomUUID());
    r.setCompanyId(COMPANY_ID);
    r.setCustomerId(customerId);
    r.setReservationNumber(number);
    r.setSaleName(saleName);
    r.setStatus(status);
    r.setOrigin(status == ReservationStatus.SALLE ? ReservationOrigin.SALLE : ReservationOrigin.RESERVATION);
    r.setTotalAmount(new BigDecimal("500.00"));
    return r;
  }

  private static ReservationInstallment installment(
      UUID reservationId,
      int number,
      String amount,
      String originalAmount,
      LocalDate dueDate) {
    ReservationInstallment ri = new ReservationInstallment();
    ri.setId(UUID.randomUUID());
    ri.setCompanyId(COMPANY_ID);
    ri.setReservationId(reservationId);
    ri.setInstallmentNumber(number);
    ri.setAmount(new BigDecimal(amount));
    ri.setOriginalAmount(new BigDecimal(originalAmount));
    ri.setDueDate(dueDate);
    return ri;
  }
}
