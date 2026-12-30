package br.com.financial.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.payment.entity.InstallmentBalanceAdjustment;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.payment.repository.InstallmentBalanceAdjustmentRepository;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentAllocationService;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
class PaymentAllocationServiceTest {

  private static final UUID COMPANY_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID RESERVATION_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
  private static final UUID INST_1_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");
  private static final UUID INST_2_ID = UUID.fromString("30000000-0000-0000-0000-000000000002");
  private static final UUID PAYMENT_1_ID = UUID.fromString("40000000-0000-0000-0000-000000000001");
  private static final UUID PAYMENT_2_ID = UUID.fromString("40000000-0000-0000-0000-000000000002");

  @Mock private ReservationRepository reservationRepository;
  @Mock private ReservationInstallmentRepository installmentRepository;
  @Mock private ReservationPaymentRepository paymentRepository;
  @Mock private PaymentAllocationRepository allocationRepository;
  @Mock private InstallmentBalanceAdjustmentRepository balanceAdjustmentRepository;

  private PaymentAllocationService service;
  private final Clock clock = Clock.fixed(Instant.parse("2027-01-10T12:00:00Z"), ZoneOffset.UTC);

  @BeforeEach
  void setUp() {
    service =
        new PaymentAllocationService(
            reservationRepository,
            installmentRepository,
            paymentRepository,
            allocationRepository,
            balanceAdjustmentRepository,
            clock);
  }

  private Reservation makeReservation(String total) {
    Reservation r = new Reservation();
    r.setId(RESERVATION_ID);
    r.setCompanyId(COMPANY_ID);
    r.setTotalAmount(new BigDecimal(total));
    r.setStatus(ReservationStatus.SALLE);
    return r;
  }

  private ReservationInstallment makeInstallment(
      UUID id, int number, String amount, LocalDate dueDate) {
    ReservationInstallment i = new ReservationInstallment();
    i.setId(id);
    i.setCompanyId(COMPANY_ID);
    i.setReservationId(RESERVATION_ID);
    i.setInstallmentNumber(number);
    i.setAmount(new BigDecimal(amount));
    i.setOriginalAmount(new BigDecimal(amount));
    i.setDueDate(dueDate);
    return i;
  }

  @Test
  void shouldLockReservationFirstAndPreserveOriginalAmountOnRedistribution() {
    Reservation reservation = makeReservation("200.00");
    ReservationInstallment i1 =
        makeInstallment(INST_1_ID, 1, "100.00", LocalDate.of(2027, 1, 15));
    ReservationInstallment i2 =
        makeInstallment(INST_2_ID, 2, "100.00", LocalDate.of(2027, 2, 15));

    when(reservationRepository.findByIdAndCompanyIdForUpdate(RESERVATION_ID, COMPANY_ID))
        .thenReturn(Optional.of(reservation));
    when(installmentRepository.findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
            COMPANY_ID, RESERVATION_ID))
        .thenReturn(List.of(i1, i2));
    when(allocationRepository.findConfirmedPaidTotalsByInstallmentMap(
            COMPANY_ID, List.of(INST_1_ID, INST_2_ID)))
        .thenReturn(Map.of(INST_1_ID, new BigDecimal("20.00")));
    when(paymentRepository.sumConfirmedAmountByCompanyIdAndReservationId(
            COMPANY_ID, RESERVATION_ID))
        .thenReturn(new BigDecimal("20.00"));
    when(paymentRepository.saveAndFlush(any(ReservationPayment.class)))
        .thenAnswer(
            inv -> {
              ReservationPayment p = inv.getArgument(0);
              p.setId(PAYMENT_2_ID);
              return p;
            });
    when(reservationRepository.saveAndFlush(any(Reservation.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    // Historical payment of R$ 20.00 already exists on I1. Paying R$ 30.00 with NEXT_INSTALLMENT
    // leaves R$ 50.00 shortfall to move from I1 to I2, while originalAmount remains R$ 100.00.
    ReservationPayment saved =
        service.registerPayment(
            COMPANY_ID,
            RESERVATION_ID,
            INST_1_ID,
            new BigDecimal("30.00"),
            PaymentMethod.PIX,
            null,
            "REF-2",
            null,
            null,
            RemainingBalanceStrategy.NEXT_INSTALLMENT);

    InOrder order = inOrder(reservationRepository, installmentRepository, paymentRepository, allocationRepository);
    order.verify(reservationRepository).findByIdAndCompanyIdForUpdate(RESERVATION_ID, COMPANY_ID);
    order.verify(installmentRepository)
        .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(COMPANY_ID, RESERVATION_ID);
    order.verify(paymentRepository).saveAndFlush(any(ReservationPayment.class));
    order.verify(allocationRepository).saveAllAndFlush(anyList());

    assertThat(saved.getAmount()).isEqualByComparingTo("30.00");
    assertThat(saved.getRemainingBalanceStrategy())
        .isEqualTo(RemainingBalanceStrategy.NEXT_INSTALLMENT);
    assertThat(i1.getAmount()).isEqualByComparingTo("50.00");
    assertThat(i1.getOriginalAmount()).isEqualByComparingTo("100.00");
    assertThat(i2.getAmount()).isEqualByComparingTo("150.00");
    assertThat(i2.getOriginalAmount()).isEqualByComparingTo("100.00");
    verify(balanceAdjustmentRepository).saveAllAndFlush(anyList());
  }

  @Test
  void shouldRestoreInstallmentAmountsWhenCancellingRedistributedPaymentWithoutDeletingAllocations() {
    Reservation reservation = makeReservation("200.00");
    ReservationInstallment i1 =
        makeInstallment(INST_1_ID, 1, "40.00", LocalDate.of(2027, 1, 15));
    ReservationInstallment i2 =
        makeInstallment(INST_2_ID, 2, "160.00", LocalDate.of(2027, 2, 15));

    ReservationPayment p1 = new ReservationPayment();
    p1.setId(PAYMENT_1_ID);
    p1.setCompanyId(COMPANY_ID);
    p1.setReservationId(RESERVATION_ID);
    p1.setReservationInstallmentId(INST_1_ID);
    p1.setAmount(new BigDecimal("40.00"));
    p1.setStatus(PaymentStatus.CONFIRMED);

    InstallmentBalanceAdjustment adj = new InstallmentBalanceAdjustment();
    adj.setId(UUID.randomUUID());
    adj.setCompanyId(COMPANY_ID);
    adj.setReservationId(RESERVATION_ID);
    adj.setPaymentId(PAYMENT_1_ID);
    adj.setSourceInstallmentId(INST_1_ID);
    adj.setTargetInstallmentId(INST_2_ID);
    adj.setAmount(new BigDecimal("60.00"));
    adj.setStrategy(RemainingBalanceStrategy.NEXT_INSTALLMENT);
    adj.setReversed(false);

    when(reservationRepository.findByIdAndCompanyIdForUpdate(RESERVATION_ID, COMPANY_ID))
        .thenReturn(Optional.of(reservation));
    when(paymentRepository.findByIdAndCompanyIdAndReservationIdForUpdate(
            PAYMENT_1_ID, COMPANY_ID, RESERVATION_ID))
        .thenReturn(Optional.of(p1));
    when(paymentRepository.saveAndFlush(any(ReservationPayment.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(balanceAdjustmentRepository
            .findAllByCompanyIdAndPaymentIdAndReversedFalseOrderByCreatedAtAsc(
                COMPANY_ID, PAYMENT_1_ID))
        .thenReturn(List.of(adj));
    when(installmentRepository.findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
            COMPANY_ID, RESERVATION_ID))
        .thenReturn(List.of(i1, i2));
    when(allocationRepository.findConfirmedPaidTotalsByInstallmentMap(
            COMPANY_ID, List.of(INST_1_ID, INST_2_ID)))
        .thenReturn(Map.of());
    when(reservationRepository.saveAndFlush(any(Reservation.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    ReservationPayment result =
        service.transitionPaymentStatus(
            COMPANY_ID, RESERVATION_ID, PAYMENT_1_ID, PaymentStatus.REFUNDED, "Estorno");

    assertThat(result.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(i1.getAmount()).isEqualByComparingTo("100.00");
    assertThat(i2.getAmount()).isEqualByComparingTo("100.00");
    assertThat(adj.isReversed()).isTrue();
    verify(allocationRepository, never()).deleteAllByCompanyIdAndPaymentId(any(), any());
    verify(allocationRepository, never()).deleteAllByCompanyIdAndReservationId(any(), any());
    verify(balanceAdjustmentRepository).saveAllAndFlush(List.of(adj));
  }
}
