package br.com.financial.installment.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.dto.UpdateInstallmentDueDateRequest;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.mapper.InstallmentMapper;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InstallmentService {

  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationRepository reservationRepository;
  private final ReservationPaymentRepository reservationPaymentRepository;
  private final FinancialStatusService financialStatusService;
  private final InstallmentMapper installmentMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public List<InstallmentResponse> listInstallments(
      UUID reservationId, InstallmentStatus status, Boolean overdueOnly) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<ReservationInstallment> installments;
    if (reservationId != null) {
      if (!reservationRepository.existsByIdAndCompanyId(reservationId, companyId)) {
        throw new ResourceNotFoundException("Reservation not found");
      }
      installments =
          reservationInstallmentRepository
              .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                  companyId, reservationId);
    } else {
      installments =
          reservationInstallmentRepository.findAllByCompanyIdOrderByDueDateAscInstallmentNumberAsc(
              companyId);
    }

    if (installments.isEmpty()) {
      return List.of();
    }

    List<UUID> installmentIds = installments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        reservationPaymentRepository.findConfirmedPaidTotalsByInstallmentMap(
            companyId, installmentIds);
    Map<UUID, Integer> numbersByReservationId =
        loadNumbersByReservationId(companyId, installments);
    Map<UUID, Integer> totalInstallmentsByReservationId =
        loadTotalInstallmentsByReservationId(companyId, installments);
    LocalDate today = LocalDate.now(clock);

    return installments.stream()
        .map(
            installment -> {
              InstallmentFinancialSummary summary =
                  financialStatusService.calculateInstallmentStatus(
                      installment.getAmount(),
                      paidTotals.getOrDefault(installment.getId(), BigDecimal.ZERO),
                      installment.getDueDate(),
                      today);
              return installmentMapper.toResponse(
                  installment,
                  summary,
                  numbersByReservationId.get(installment.getReservationId()),
                  totalInstallmentsByReservationId.get(installment.getReservationId()));
            })
        .filter(response -> status == null || response.status() == status)
        .filter(response -> !Boolean.TRUE.equals(overdueOnly) || response.overdue())
        .toList();
  }

  @Transactional(readOnly = true)
  public InstallmentResponse getInstallment(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReservationInstallment installment =
        reservationInstallmentRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    return buildSingleResponse(companyId, installment);
  }

  @Transactional
  public InstallmentResponse updateInstallmentDueDate(
      UUID id, UpdateInstallmentDueDateRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReservationInstallment installment =
        reservationInstallmentRepository
            .findByIdAndCompanyIdForUpdate(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(installment.getReservationId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus() == ReservationStatus.CANCELLED) {
      throw new ConflictException(
          "Cancelled reservations cannot have installment due dates modified");
    }

    installment.setDueDate(request.dueDate());
    installment = reservationInstallmentRepository.save(installment);

    return buildSingleResponse(companyId, installment);
  }

  private InstallmentResponse buildSingleResponse(
      UUID companyId, ReservationInstallment installment) {
    BigDecimal paid =
        reservationPaymentRepository.sumConfirmedAmountByCompanyIdAndReservationInstallmentId(
            companyId, installment.getId());
    InstallmentFinancialSummary summary =
        financialStatusService.calculateInstallmentStatus(
            installment.getAmount(), paid, installment.getDueDate(), LocalDate.now(clock));
    Integer number =
        reservationRepository
            .findByIdAndCompanyId(installment.getReservationId(), companyId)
            .map(Reservation::getReservationNumber)
            .orElse(null);
    int totalInstallments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, installment.getReservationId())
            .size();
    return installmentMapper.toResponse(
        installment, summary, number, totalInstallments > 0 ? totalInstallments : null);
  }

  private Map<UUID, Integer> loadNumbersByReservationId(
      UUID companyId, List<ReservationInstallment> installments) {
    List<UUID> resIds =
        installments.stream().map(ReservationInstallment::getReservationId).distinct().toList();
    Map<UUID, Integer> map = new HashMap<>();
    for (UUID rId : resIds) {
      reservationRepository
          .findByIdAndCompanyId(rId, companyId)
          .ifPresent(r -> map.put(r.getId(), r.getReservationNumber()));
    }
    return map;
  }

  private Map<UUID, Integer> loadTotalInstallmentsByReservationId(
      UUID companyId, List<ReservationInstallment> installments) {
    List<UUID> resIds =
        installments.stream().map(ReservationInstallment::getReservationId).distinct().toList();
    if (resIds.isEmpty()) {
      return Map.of();
    }
    return reservationInstallmentRepository
        .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
            companyId, resIds)
        .stream()
        .collect(
            Collectors.groupingBy(
                ReservationInstallment::getReservationId, Collectors.summingInt(ignored -> 1)));
  }
}
