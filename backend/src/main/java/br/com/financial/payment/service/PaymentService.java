package br.com.financial.payment.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.dto.UpdatePaymentRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.mapper.PaymentMapper;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.reconciliation.service.PaymentReconciliationService;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.security.TenantAccessGuard;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class PaymentService {

  private final ReservationPaymentRepository reservationPaymentRepository;
  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationRepository reservationRepository;
  private final PaymentMapper paymentMapper;
  private final PaymentReconciliationService paymentReconciliationService;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional
  public PaymentResponse registerPayment(UUID installmentId, CreatePaymentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    ReservationInstallment installment =
        reservationInstallmentRepository
            .findByIdAndCompanyIdForUpdate(installmentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(installment.getReservationId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException(
          "Cannot register payment for a cancelled reservation");
    }

    BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);

    ReservationPayment payment = new ReservationPayment();
    payment.setCompanyId(companyId);
    payment.setReservationId(reservation.getId());
    payment.setReservationInstallmentId(installmentId);
    payment.setAmount(amount);
    payment.setPaymentMethod(request.paymentMethod());
    payment.setPaymentDate(
        request.paymentDate() != null ? request.paymentDate() : Instant.now(clock));
    payment.setStatus(PaymentStatus.CONFIRMED);
    payment.setTransactionReference(trimToNull(request.transactionReference()));
    payment.setNotes(trimToNull(request.notes()));

    payment = reservationPaymentRepository.saveAndFlush(payment);
    paymentReconciliationService.reconcileReservation(
        companyId,
        reservation,
        payment.getId(),
        Boolean.TRUE.equals(request.carryForwardUnderpayment()));
    return enrichPaymentList(companyId, List.of(payment)).getFirst();
  }

  @Transactional
  public PaymentResponse updatePayment(UUID paymentId, UpdatePaymentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyIdForUpdate(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(payment.getReservationId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException(
          "Cannot edit payment for a cancelled reservation");
    }

    payment.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
    payment.setPaymentMethod(request.paymentMethod());
    if (request.paymentDate() != null) {
      payment.setPaymentDate(request.paymentDate());
    }
    payment.setTransactionReference(trimToNull(request.transactionReference()));
    payment.setNotes(trimToNull(request.notes()));

    payment = reservationPaymentRepository.saveAndFlush(payment);
    paymentReconciliationService.reconcileReservation(
        companyId,
        reservation,
        payment.getId(),
        Boolean.TRUE.equals(request.carryForwardUnderpayment()));
    return enrichPaymentList(companyId, List.of(payment)).getFirst();
  }

  @Transactional
  public PaymentResponse cancelPayment(UUID paymentId, PaymentActionRequest request) {
    return transitionPaymentStatus(paymentId, PaymentStatus.CANCELLED, request);
  }

  @Transactional
  public PaymentResponse refundPayment(UUID paymentId, PaymentActionRequest request) {
    return transitionPaymentStatus(paymentId, PaymentStatus.REFUNDED, request);
  }

  @Transactional
  public void deletePayment(UUID paymentId) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyIdForUpdate(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(payment.getReservationId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException(
          "Cannot delete payment for a cancelled reservation");
    }

    reservationPaymentRepository.delete(payment);
    reservationPaymentRepository.flush();
    paymentReconciliationService.reconcileReservation(companyId, reservation, null, false);
  }

  @Transactional(readOnly = true)
  public PaymentResponse getPayment(UUID paymentId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyId(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
    return enrichPaymentList(companyId, List.of(payment)).getFirst();
  }

  @Transactional(readOnly = true)
  public List<PaymentResponse> listPayments(
      UUID installmentId, UUID reservationId, PaymentStatus status, PaymentMethod paymentMethod) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    if (installmentId != null
        && reservationInstallmentRepository.findByIdAndCompanyId(installmentId, companyId).isEmpty()) {
      throw new ResourceNotFoundException("Installment not found");
    }

    if (reservationId != null && !reservationRepository.existsByIdAndCompanyId(reservationId, companyId)) {
      throw new ResourceNotFoundException("Reservation not found");
    }

    Specification<ReservationPayment> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(cb.equal(root.get("companyId"), companyId));
          if (installmentId != null) {
            predicates.add(cb.equal(root.get("reservationInstallmentId"), installmentId));
          }
          if (reservationId != null) {
            predicates.add(cb.equal(root.get("reservationId"), reservationId));
          }
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (paymentMethod != null) {
            predicates.add(cb.equal(root.get("paymentMethod"), paymentMethod));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Sort sort = Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("createdAt"));
    List<ReservationPayment> found = reservationPaymentRepository.findAll(spec, sort);
    return enrichPaymentList(companyId, found);
  }

  private List<PaymentResponse> enrichPaymentList(
      UUID companyId, List<ReservationPayment> payments) {
    if (payments.isEmpty()) {
      return List.of();
    }
    Set<UUID> reservationIds =
        payments.stream().map(ReservationPayment::getReservationId).collect(Collectors.toSet());
    Map<UUID, Reservation> reservationsById = new HashMap<>();
    for (Reservation r : reservationRepository.findAllById(reservationIds)) {
      if (companyId.equals(r.getCompanyId())) {
        reservationsById.put(r.getId(), r);
      }
    }

    Map<UUID, List<ReservationInstallment>> installmentsByReservationId =
        reservationIds.isEmpty()
            ? Map.of()
            : reservationInstallmentRepository
                .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                    companyId, reservationIds)
                .stream()
                .collect(Collectors.groupingBy(ReservationInstallment::getReservationId));

    Map<UUID, ReservationInstallment> installmentsById = new HashMap<>();
    for (List<ReservationInstallment> list : installmentsByReservationId.values()) {
      for (ReservationInstallment inst : list) {
        installmentsById.put(inst.getId(), inst);
      }
    }

    Map<UUID, List<ReservationPayment>> paymentsByReservationId =
        reservationIds.isEmpty()
            ? Map.of()
            : reservationPaymentRepository
                .findAllByCompanyIdAndReservationIdInOrderByPaymentDateDescCreatedAtDesc(
                    companyId, reservationIds)
                .stream()
                .collect(Collectors.groupingBy(ReservationPayment::getReservationId));

    Map<UUID, PaymentPosition> positionsByPaymentId = new HashMap<>();
    for (UUID rId : reservationIds) {
      Reservation r = reservationsById.get(rId);
      if (r != null) {
        positionsByPaymentId.putAll(
            PaymentSequenceCalculator.computeForReservation(
                r,
                installmentsByReservationId.getOrDefault(rId, List.of()),
                paymentsByReservationId.getOrDefault(rId, List.of())));
      }
    }

    return payments.stream()
        .map(
            p -> {
              Reservation r = reservationsById.get(p.getReservationId());
              List<ReservationInstallment> resInsts =
                  installmentsByReservationId.getOrDefault(p.getReservationId(), List.of());
              ReservationInstallment inst =
                  p.getReservationInstallmentId() != null
                      ? installmentsById.get(p.getReservationInstallmentId())
                      : null;
              PaymentPosition pos = positionsByPaymentId.get(p.getId());
              return paymentMapper.toResponse(
                  p,
                  p.getReservationId(),
                  r != null ? r.getReservationNumber() : null,
                  inst != null ? inst.getInstallmentNumber() : null,
                  inst != null && !resInsts.isEmpty() ? resInsts.size() : null,
                  pos != null ? pos.paymentNumber() : null,
                  pos != null ? pos.expectedPayments() : null);
            })
        .toList();
  }

  private PaymentResponse transitionPaymentStatus(
      UUID paymentId, PaymentStatus targetStatus, PaymentActionRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    ReservationPayment payment =
        reservationPaymentRepository
            .findByIdAndCompanyIdForUpdate(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(payment.getReservationId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (payment.getStatus() != PaymentStatus.CONFIRMED) {
      String verb = targetStatus == PaymentStatus.CANCELLED ? "cancelled" : "refunded";
      throw new ConflictException("Only CONFIRMED payments can be " + verb);
    }

    payment.setStatus(targetStatus);
    if (request != null && StringUtils.hasText(request.notes())) {
      String note = request.notes().trim();
      payment.setNotes(
          StringUtils.hasText(payment.getNotes()) ? payment.getNotes() + "\n" + note : note);
    }

    payment = reservationPaymentRepository.saveAndFlush(payment);
    paymentReconciliationService.reconcileReservation(companyId, reservation, payment.getId(), false);
    return enrichPaymentList(companyId, List.of(payment)).getFirst();
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
