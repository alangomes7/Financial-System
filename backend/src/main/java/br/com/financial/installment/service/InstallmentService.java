package br.com.financial.installment.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.dto.UpcomingPaymentItemResponse;
import br.com.financial.installment.dto.UpcomingPaymentsPageResponse;
import br.com.financial.installment.dto.UpdateInstallmentDueDateRequest;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import br.com.financial.installment.mapper.InstallmentMapper;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.installment.service.FinancialStatusService.UpcomingPaymentFinancialSummary;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InstallmentService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationRepository reservationRepository;
  private final PaymentAllocationRepository paymentAllocationRepository;
  private final CustomerRepository customerRepository;
  private final CompanySettingsService companySettingsService;
  private final FinancialStatusService financialStatusService;
  private final InstallmentMapper installmentMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public UpcomingPaymentsPageResponse listUpcomingPayments(
      UUID customerId,
      UpcomingPaymentStatus status,
      String search,
      String sortDir,
      int page,
      int size) {
    if (page < 0) {
      throw new BadRequestException("Page index must not be negative");
    }
    if (size < 1 || size > 100) {
      throw new BadRequestException("Page size must be between 1 and 100");
    }
    String normalizedSortDir =
        sortDir == null || sortDir.isBlank() ? "asc" : sortDir.trim().toLowerCase(Locale.ROOT);
    if (!"asc".equals(normalizedSortDir) && !"desc".equals(normalizedSortDir)) {
      throw new BadRequestException("Sort direction must be 'asc' or 'desc'");
    }

    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    ZoneId zoneId = companySettingsService.resolveZoneId(settings);
    LocalDate today = clock.instant().atZone(zoneId).toLocalDate();

    List<Reservation> activeReservations =
        customerId != null
            ? reservationRepository.findAllByCompanyIdAndCustomerIdAndStatusNot(
                companyId, customerId, ReservationStatus.CANCELLED)
            : reservationRepository.findAllByCompanyIdAndStatusNot(
                companyId, ReservationStatus.CANCELLED);

    if (activeReservations.isEmpty()) {
      return emptyUpcomingPage(page, size);
    }

    Map<UUID, Reservation> reservationsById =
        activeReservations.stream().collect(Collectors.toMap(Reservation::getId, r -> r));

    List<ReservationInstallment> installments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                companyId, reservationsById.keySet());

    if (installments.isEmpty()) {
      return emptyUpcomingPage(page, size);
    }

    Map<UUID, Integer> totalInstallmentsByReservationId =
        installments.stream()
            .collect(
                Collectors.groupingBy(
                    ReservationInstallment::getReservationId,
                    Collectors.summingInt(ignored -> 1)));

    List<UUID> installmentIds = installments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
            companyId, installmentIds);

    record OutstandingCandidate(
        ReservationInstallment installment,
        Reservation reservation,
        UpcomingPaymentFinancialSummary summary) {}

    List<OutstandingCandidate> candidates = new ArrayList<>();
    for (ReservationInstallment installment : installments) {
      Reservation reservation = reservationsById.get(installment.getReservationId());
      if (reservation == null) {
        continue;
      }
      UpcomingPaymentFinancialSummary summary =
          financialStatusService.calculateUpcomingPaymentStatus(
              installment.getAmount(),
              paidTotals.getOrDefault(installment.getId(), BigDecimal.ZERO),
              installment.getDueDate(),
              today);
      if (summary.outstandingBalance().compareTo(ZERO) > 0) {
        candidates.add(new OutstandingCandidate(installment, reservation, summary));
      }
    }

    if (candidates.isEmpty()) {
      return emptyUpcomingPage(page, size);
    }

    Set<UUID> customerIds =
        candidates.stream()
            .map(c -> c.reservation().getCustomerId())
            .collect(Collectors.toSet());
    Map<UUID, Customer> customersById =
        customerRepository.findAllByIdInAndCompanyId(customerIds, companyId).stream()
            .collect(Collectors.toMap(Customer::getId, c -> c));

    String normalizedSearch =
        search == null || search.isBlank() ? null : search.trim().toLowerCase(Locale.ROOT);

    List<UpcomingPaymentItemResponse> filtered = new ArrayList<>();
    BigDecimal totalOutstandingAmount = ZERO;
    long overdueCount = 0;
    long dueTodayCount = 0;
    long upcomingCount = 0;
    long partiallyPaidCount = 0;

    for (OutstandingCandidate candidate : candidates) {
      UpcomingPaymentFinancialSummary summary = candidate.summary();
      if (!summary.matchesStatusFilter(status)) {
        continue;
      }

      ReservationInstallment installment = candidate.installment();
      Reservation reservation = candidate.reservation();
      Customer customer = customersById.get(reservation.getCustomerId());
      String customerName = customer != null ? customer.getName() : "";
      String customerWhatsapp = customer != null ? customer.getWhatsapp() : null;

      if (normalizedSearch != null
          && !matchesSearch(normalizedSearch, customerName, reservation)) {
        continue;
      }

      BigDecimal currentAmount =
          (installment.getAmount() != null ? installment.getAmount() : ZERO)
              .setScale(2, RoundingMode.HALF_UP);
      BigDecimal originalAmount =
          (installment.getOriginalAmount() != null
                  ? installment.getOriginalAmount()
                  : currentAmount)
              .setScale(2, RoundingMode.HALF_UP);

      UpcomingPaymentItemResponse item =
          new UpcomingPaymentItemResponse(
              installment.getId(),
              reservation.getId(),
              reservation.getReservationNumber(),
              reservation.getSaleName(),
              reservation.getStatus(),
              reservation.getOrigin(),
              reservation.getCustomerId(),
              customerName,
              customerWhatsapp,
              installment.getInstallmentNumber(),
              totalInstallmentsByReservationId.get(reservation.getId()),
              installment.getDueDate(),
              originalAmount,
              currentAmount,
              summary.paidAmount(),
              summary.outstandingBalance(),
              summary.installmentStatus(),
              summary.paymentStatus(),
              summary.overdue(),
              summary.dueToday(),
              summary.partiallyPaid(),
              summary.daysOverdue());
      filtered.add(item);

      totalOutstandingAmount = totalOutstandingAmount.add(summary.outstandingBalance());
      if (summary.overdue()) {
        overdueCount++;
      }
      if (summary.dueToday()) {
        dueTodayCount++;
      }
      if (summary.paymentStatus() == UpcomingPaymentStatus.UPCOMING) {
        upcomingCount++;
      }
      if (summary.partiallyPaid()) {
        partiallyPaidCount++;
      }
    }

    Comparator<LocalDate> dueDateComparator =
        "desc".equals(normalizedSortDir)
            ? Comparator.nullsLast(Comparator.reverseOrder())
            : Comparator.nullsLast(Comparator.naturalOrder());

    filtered.sort(
        Comparator.comparing(UpcomingPaymentItemResponse::dueDate, dueDateComparator)
            .thenComparing(
                UpcomingPaymentItemResponse::saleNumber,
                Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(
                UpcomingPaymentItemResponse::installmentNumber,
                Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(UpcomingPaymentItemResponse::installmentId));

    long totalElements = filtered.size();
    int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
    int fromIndex = Math.min(page * size, filtered.size());
    int toIndex = Math.min(fromIndex + size, filtered.size());
    List<UpcomingPaymentItemResponse> pageItems = filtered.subList(fromIndex, toIndex);

    return new UpcomingPaymentsPageResponse(
        pageItems,
        page,
        size,
        totalElements,
        totalPages,
        totalOutstandingAmount.setScale(2, RoundingMode.HALF_UP),
        overdueCount,
        dueTodayCount,
        upcomingCount,
        partiallyPaidCount);
  }

  private static UpcomingPaymentsPageResponse emptyUpcomingPage(int page, int size) {
    return new UpcomingPaymentsPageResponse(List.of(), page, size, 0, 0, ZERO, 0, 0, 0, 0);
  }

  private static boolean matchesSearch(
      String normalizedSearch, String customerName, Reservation reservation) {
    if (customerName != null && customerName.toLowerCase(Locale.ROOT).contains(normalizedSearch)) {
      return true;
    }
    if (reservation.getSaleName() != null
        && reservation.getSaleName().toLowerCase(Locale.ROOT).contains(normalizedSearch)) {
      return true;
    }
    Integer saleNumber = reservation.getReservationNumber();
    if (saleNumber != null) {
      String plain = String.valueOf(saleNumber);
      String hash = "#" + plain;
      String padded = String.format(Locale.ROOT, "%03d", saleNumber);
      String paddedHash = "#" + padded;
      String saleRef = "venda " + paddedHash;
      String resRef = "reserva " + paddedHash;
      if (plain.contains(normalizedSearch)
          || hash.contains(normalizedSearch)
          || paddedHash.contains(normalizedSearch)
          || saleRef.contains(normalizedSearch)
          || resRef.contains(normalizedSearch)) {
        return true;
      }
    }
    return reservation.getId().toString().toLowerCase(Locale.ROOT).contains(normalizedSearch);
  }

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
        paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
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
        paymentAllocationRepository.sumConfirmedAllocatedByCompanyIdAndInstallmentId(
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
    if (resIds.isEmpty()) {
      return Map.of();
    }
    return reservationRepository.findAllByCompanyIdAndIdIn(companyId, resIds).stream()
        .collect(Collectors.toMap(Reservation::getId, Reservation::getReservationNumber));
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
