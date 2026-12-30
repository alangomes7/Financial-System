package br.com.financial.payment.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.payment.entity.InstallmentBalanceAdjustment;
import br.com.financial.payment.entity.PaymentAllocation;
import br.com.financial.payment.entity.PaymentAllocationStrategy;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.entity.RemainingBalanceStrategy;
import br.com.financial.payment.repository.InstallmentBalanceAdjustmentRepository;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentAllocationCalculator.AllocationLine;
import br.com.financial.payment.service.PaymentAllocationCalculator.AllocationPlan;
import br.com.financial.payment.service.PaymentAllocationCalculator.BalanceRedistributionLine;
import br.com.financial.payment.service.PaymentAllocationCalculator.InstallmentSnapshot;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class PaymentAllocationService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private final ReservationRepository reservationRepository;
  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationPaymentRepository reservationPaymentRepository;
  private final PaymentAllocationRepository paymentAllocationRepository;
  private final InstallmentBalanceAdjustmentRepository balanceAdjustmentRepository;
  private final Clock clock;

  @Transactional
  public ReservationPayment registerPayment(
      UUID companyId,
      UUID reservationId,
      UUID targetInstallmentId,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      String transactionReference,
      String notes,
      PaymentAllocationStrategy allocationStrategy,
      RemainingBalanceStrategy remainingBalanceStrategy) {
    // Always lock Reservation FIRST to prevent deadlocks and serialize concurrent payments
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException("Cannot register payment for a cancelled reservation");
    }

    AllocationPlan plan =
        buildPlan(
            companyId,
            reservation,
            targetInstallmentId,
            amount,
            allocationStrategy,
            remainingBalanceStrategy);

    ReservationPayment payment = new ReservationPayment();
    payment.setCompanyId(companyId);
    payment.setReservationId(reservationId);
    payment.setReservationInstallmentId(plan.primaryInstallmentId());
    payment.setAmount(PaymentAllocationCalculator.normalize(amount));
    payment.setPaymentMethod(paymentMethod);
    payment.setPaymentDate(paymentDate != null ? paymentDate : Instant.now(clock));
    payment.setStatus(PaymentStatus.CONFIRMED);
    payment.setTransactionReference(trimToNull(transactionReference));
    payment.setNotes(trimToNull(notes));
    payment.setAllocationStrategy(plan.effectiveAllocationStrategy());
    payment.setRemainingBalanceStrategy(plan.effectiveRemainingBalanceStrategy());
    payment = reservationPaymentRepository.saveAndFlush(payment);

    persistPlan(companyId, reservation, payment, plan);
    touchReservation(reservation);
    return payment;
  }

  @Transactional
  public ReservationPayment updatePayment(
      UUID companyId,
      UUID reservationId,
      UUID paymentId,
      UUID targetInstallmentId,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      String transactionReference,
      String notes,
      PaymentAllocationStrategy allocationStrategy,
      RemainingBalanceStrategy remainingBalanceStrategy) {
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException("Cannot edit payment for a cancelled reservation");
    }

    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyIdAndReservationIdForUpdate(paymentId, companyId, reservationId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation payment not found"));

    if (payment.getStatus() != PaymentStatus.CONFIRMED) {
      throw new ConflictException("Only CONFIRMED payments can be edited");
    }

    // Undo previous allocations and reversible balance adjustments first
    reverseAdjustmentsIfSafe(companyId, reservationId, paymentId, true);
    paymentAllocationRepository.deleteAllByCompanyIdAndPaymentId(companyId, paymentId);
    paymentAllocationRepository.flush();

    // Temporarily exclude this payment from confirmed totals by setting amount to 0 in memory via status swap
    payment.setStatus(PaymentStatus.CANCELLED);
    reservationPaymentRepository.saveAndFlush(payment);

    UUID effectiveTargetInstallmentId =
        targetInstallmentId != null ? targetInstallmentId : payment.getReservationInstallmentId();

    AllocationPlan plan =
        buildPlan(
            companyId,
            reservation,
            effectiveTargetInstallmentId,
            amount,
            allocationStrategy,
            remainingBalanceStrategy);

    payment.setStatus(PaymentStatus.CONFIRMED);
    payment.setReservationInstallmentId(plan.primaryInstallmentId());
    payment.setAmount(PaymentAllocationCalculator.normalize(amount));
    payment.setPaymentMethod(paymentMethod);
    if (paymentDate != null) {
      payment.setPaymentDate(paymentDate);
    }
    payment.setTransactionReference(trimToNull(transactionReference));
    payment.setNotes(trimToNull(notes));
    payment.setAllocationStrategy(plan.effectiveAllocationStrategy());
    payment.setRemainingBalanceStrategy(plan.effectiveRemainingBalanceStrategy());
    payment = reservationPaymentRepository.saveAndFlush(payment);

    persistPlan(companyId, reservation, payment, plan);
    touchReservation(reservation);
    return payment;
  }

  @Transactional
  public ReservationPayment transitionPaymentStatus(
      UUID companyId,
      UUID reservationId,
      UUID paymentId,
      PaymentStatus targetStatus,
      String notes) {
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException("Cannot modify payments for a cancelled reservation");
    }

    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyIdAndReservationIdForUpdate(paymentId, companyId, reservationId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation payment not found"));

    if (payment.getStatus() != PaymentStatus.CONFIRMED) {
      String verb = targetStatus == PaymentStatus.CANCELLED ? "cancelled" : "refunded";
      throw new ConflictException("Only CONFIRMED payments can be " + verb);
    }

    payment.setStatus(targetStatus);
    if (StringUtils.hasText(notes)) {
      String note = notes.trim();
      payment.setNotes(
          StringUtils.hasText(payment.getNotes()) ? payment.getNotes() + "\n" + note : note);
    }
    payment = reservationPaymentRepository.saveAndFlush(payment);

    // Keep payment_allocations rows for full audit history (confirmed sums filter status = CONFIRMED).
    // Reverse balance adjustments when reversing does not drop any target below its remaining confirmed paid total.
    reverseAdjustmentsIfSafe(companyId, reservationId, paymentId, false);
    touchReservation(reservation);
    return payment;
  }

  @Transactional
  public void deletePayment(UUID companyId, UUID reservationId, UUID paymentId) {
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException("Cannot delete payments for a cancelled reservation");
    }

    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyIdAndReservationIdForUpdate(paymentId, companyId, reservationId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation payment not found"));

    if (payment.getStatus() == PaymentStatus.CONFIRMED) {
      payment.setStatus(PaymentStatus.CANCELLED);
      reservationPaymentRepository.saveAndFlush(payment);
      reverseAdjustmentsIfSafe(companyId, reservationId, paymentId, true);
    }

    balanceAdjustmentRepository.deleteAllByCompanyIdAndPaymentId(companyId, paymentId);
    paymentAllocationRepository.deleteAllByCompanyIdAndPaymentId(companyId, paymentId);
    reservationPaymentRepository.delete(payment);
    reservationPaymentRepository.flush();
    touchReservation(reservation);
  }

  private AllocationPlan buildPlan(
      UUID companyId,
      Reservation reservation,
      UUID targetInstallmentId,
      BigDecimal amount,
      PaymentAllocationStrategy allocationStrategy,
      RemainingBalanceStrategy remainingBalanceStrategy) {
    List<ReservationInstallment> installments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservation.getId());

    List<UUID> installmentIds = installments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidByInstallmentId =
        installmentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, installmentIds);

    BigDecimal totalConfirmedPaid =
        reservationPaymentRepository.sumConfirmedAmountByCompanyIdAndReservationId(
            companyId, reservation.getId());

    List<InstallmentSnapshot> snapshots =
        installments.stream()
            .map(
                inst ->
                    new InstallmentSnapshot(
                        inst.getId(),
                        inst.getInstallmentNumber(),
                        inst.getDueDate(),
                        inst.getAmount(),
                        paidByInstallmentId.getOrDefault(inst.getId(), ZERO)))
            .toList();

    return PaymentAllocationCalculator.calculate(
        reservation.getTotalAmount(),
        totalConfirmedPaid,
        snapshots,
        targetInstallmentId,
        amount,
        allocationStrategy,
        remainingBalanceStrategy);
  }

  private void persistPlan(
      UUID companyId, Reservation reservation, ReservationPayment payment, AllocationPlan plan) {
    if (!plan.allocations().isEmpty()) {
      List<PaymentAllocation> entities = new ArrayList<>(plan.allocations().size());
      for (AllocationLine line : plan.allocations()) {
        PaymentAllocation pa = new PaymentAllocation();
        pa.setCompanyId(companyId);
        pa.setPaymentId(payment.getId());
        pa.setReservationId(reservation.getId());
        pa.setInstallmentId(line.installmentId());
        pa.setAllocatedAmount(line.allocatedAmount());
        pa.setAllocationOrder(line.allocationOrder());
        entities.add(pa);
      }
      paymentAllocationRepository.saveAllAndFlush(entities);
    }

    if (!plan.updatedInstallmentAmounts().isEmpty()) {
      List<ReservationInstallment> installments =
          reservationInstallmentRepository
              .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                  companyId, reservation.getId());
      List<ReservationInstallment> modified = new ArrayList<>();
      for (ReservationInstallment inst : installments) {
        BigDecimal nextAmount = plan.updatedInstallmentAmounts().get(inst.getId());
        if (nextAmount != null) {
          // Only update current amount; originalAmount is preserved untouched for auditability.
          inst.setAmount(nextAmount);
          modified.add(inst);
        }
      }
      if (!modified.isEmpty()) {
        reservationInstallmentRepository.saveAllAndFlush(modified);
      }
    }

    if (!plan.balanceAdjustments().isEmpty()) {
      List<InstallmentBalanceAdjustment> adjEntities =
          new ArrayList<>(plan.balanceAdjustments().size());
      for (BalanceRedistributionLine line : plan.balanceAdjustments()) {
        InstallmentBalanceAdjustment adj = new InstallmentBalanceAdjustment();
        adj.setCompanyId(companyId);
        adj.setReservationId(reservation.getId());
        adj.setPaymentId(payment.getId());
        adj.setSourceInstallmentId(line.sourceInstallmentId());
        adj.setTargetInstallmentId(line.targetInstallmentId());
        adj.setAmount(line.amount());
        adj.setStrategy(line.strategy());
        adj.setReversed(false);
        adjEntities.add(adj);
      }
      balanceAdjustmentRepository.saveAllAndFlush(adjEntities);
    }
  }

  private void reverseAdjustmentsIfSafe(
      UUID companyId, UUID reservationId, UUID paymentId, boolean deleteAdjustments) {
    List<InstallmentBalanceAdjustment> adjustments =
        balanceAdjustmentRepository
            .findAllByCompanyIdAndPaymentIdAndReversedFalseOrderByCreatedAtAsc(
                companyId, paymentId);
    if (adjustments.isEmpty()) {
      return;
    }

    List<ReservationInstallment> installments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservationId);
    Map<UUID, ReservationInstallment> byId =
        installments.stream()
            .collect(Collectors.toMap(ReservationInstallment::getId, Function.identity()));
    List<UUID> installmentIds = installments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> confirmedPaidById =
        installmentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, installmentIds);

    Map<UUID, BigDecimal> proposedDelta = new java.util.HashMap<>();
    for (InstallmentBalanceAdjustment adj : adjustments) {
      BigDecimal amt = PaymentAllocationCalculator.normalize(adj.getAmount());
      proposedDelta.merge(adj.getSourceInstallmentId(), amt, BigDecimal::add);
      proposedDelta.merge(adj.getTargetInstallmentId(), amt.negate(), BigDecimal::add);
    }

    boolean safe = true;
    for (Map.Entry<UUID, BigDecimal> entry : proposedDelta.entrySet()) {
      ReservationInstallment inst = byId.get(entry.getKey());
      if (inst == null) {
        safe = false;
        break;
      }
      BigDecimal nextAmount = inst.getAmount().add(entry.getValue()).setScale(2, RoundingMode.HALF_UP);
      BigDecimal paid =
          confirmedPaidById.getOrDefault(inst.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
      if (nextAmount.compareTo(ZERO) < 0 || nextAmount.compareTo(paid) < 0) {
        safe = false;
        break;
      }
    }

    if (!safe) {
      return;
    }

    List<ReservationInstallment> modified = new ArrayList<>();
    for (Map.Entry<UUID, BigDecimal> entry : proposedDelta.entrySet()) {
      ReservationInstallment inst = byId.get(entry.getKey());
      inst.setAmount(inst.getAmount().add(entry.getValue()).setScale(2, RoundingMode.HALF_UP));
      modified.add(inst);
    }
    reservationInstallmentRepository.saveAllAndFlush(modified);

    if (deleteAdjustments) {
      balanceAdjustmentRepository.deleteAll(adjustments);
      balanceAdjustmentRepository.flush();
    } else {
      for (InstallmentBalanceAdjustment adj : adjustments) {
        adj.setReversed(true);
      }
      balanceAdjustmentRepository.saveAllAndFlush(adjustments);
    }
  }

  private void touchReservation(Reservation reservation) {
    reservation.setUpdatedAt(Instant.now(clock));
    reservationRepository.saveAndFlush(reservation);
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
