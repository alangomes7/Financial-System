package br.com.financial.dashboard.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.dashboard.dto.CustomerFinancialHistoryResponse;
import br.com.financial.dashboard.dto.FinancialSummaryResponse;
import br.com.financial.dashboard.dto.InventoryReportItemResponse;
import br.com.financial.dashboard.dto.InventoryReportResponse;
import br.com.financial.dashboard.dto.MonthlyFinancialReportItemResponse;
import br.com.financial.dashboard.dto.MonthlyFinancialReportResponse;
import br.com.financial.dashboard.dto.OverdueInstallmentResponse;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.PaymentAllocation;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.mapper.PaymentMapper;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentSequenceCalculator;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DashboardReportService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private final ReservationRepository reservationRepository;
  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationPaymentRepository reservationPaymentRepository;
  private final PaymentAllocationRepository paymentAllocationRepository;
  private final CustomerRepository customerRepository;
  private final ProductRepository productRepository;
  private final FinancialStatusService financialStatusService;
  private final ReservationService reservationService;
  private final PaymentMapper paymentMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public FinancialSummaryResponse getFinancialSummary() {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<Reservation> allReservations =
        reservationRepository.findAllByCompanyIdOrderByReservationDateDescCreatedAtDesc(companyId);

    long activeCount = 0;
    long pendingCount = 0;
    long cancelledCount = 0;
    BigDecimal totalAmount = ZERO;
    List<UUID> activeIds = new ArrayList<>();

    for (Reservation r : allReservations) {
      if (r.getStatus() == ReservationStatus.CANCELLED) {
        cancelledCount++;
      } else if (r.getStatus() == ReservationStatus.PENDING) {
        pendingCount++;
        totalAmount = totalAmount.add(r.getTotalAmount());
        activeIds.add(r.getId());
      } else {
        activeCount++;
        totalAmount = totalAmount.add(r.getTotalAmount());
        activeIds.add(r.getId());
      }
    }

    List<ReservationPayment> confirmedPayments =
        reservationPaymentRepository.findAllByCompanyIdAndStatusOrderByPaymentDateDescCreatedAtDesc(
            companyId, PaymentStatus.CONFIRMED);
    BigDecimal totalReceivedPayments =
        confirmedPayments.stream()
            .map(ReservationPayment::getAmount)
            .reduce(ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

    BigDecimal totalOutstandingBalance = ZERO;
    long overdueInstallmentsCount = 0;
    BigDecimal overdueAmount = ZERO;

    if (!activeIds.isEmpty()) {
      ConfirmedInstallmentContext context = loadInstallments(companyId, activeIds);
      LocalDate today = LocalDate.now(clock);

      for (ReservationInstallment installment : context.installments()) {
        InstallmentFinancialSummary summary = summarizeInstallment(installment, context, today);
        totalOutstandingBalance = totalOutstandingBalance.add(summary.outstandingBalance());
        if (summary.overdue()) {
          overdueInstallmentsCount++;
          overdueAmount = overdueAmount.add(summary.outstandingBalance());
        }
      }
    }

    return new FinancialSummaryResponse(
        activeCount,
        pendingCount,
        cancelledCount,
        totalAmount.setScale(2, RoundingMode.HALF_UP),
        confirmedPayments.size(),
        totalReceivedPayments,
        totalOutstandingBalance.setScale(2, RoundingMode.HALF_UP),
        overdueInstallmentsCount,
        overdueAmount.setScale(2, RoundingMode.HALF_UP));
  }

  @Transactional(readOnly = true)
  public List<OverdueInstallmentResponse> getOverdueInstallments() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Reservation> activeReservations =
        reservationRepository.findAllByCompanyIdOrderByReservationDateDescCreatedAtDesc(companyId)
            .stream()
            .filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
            .toList();

    if (activeReservations.isEmpty()) {
      return List.of();
    }

    Map<UUID, Reservation> byId =
        activeReservations.stream().collect(Collectors.toMap(Reservation::getId, r -> r));
    ConfirmedInstallmentContext context =
        loadInstallments(companyId, byId.keySet().stream().toList());
    Map<UUID, Integer> totalInstallmentsByResId =
        context.installments().stream()
            .collect(
                Collectors.groupingBy(
                    ReservationInstallment::getReservationId,
                    Collectors.summingInt(ignored -> 1)));

    if (context.installments().isEmpty()) {
      return List.of();
    }

    LocalDate today = LocalDate.now(clock);
    List<ReservationInstallment> overdueInstallments = new ArrayList<>();
    Map<UUID, InstallmentFinancialSummary> summariesById = new HashMap<>();

    for (ReservationInstallment installment : context.installments()) {
      InstallmentFinancialSummary summary = summarizeInstallment(installment, context, today);
      if (summary.overdue()) {
        overdueInstallments.add(installment);
        summariesById.put(installment.getId(), summary);
      }
    }

    if (overdueInstallments.isEmpty()) {
      return List.of();
    }

    Set<UUID> customerIds =
        overdueInstallments.stream()
            .map(i -> byId.get(i.getReservationId()).getCustomerId())
            .collect(Collectors.toSet());
    Map<UUID, String> customerNamesById =
        customerRepository.findAllByIdInAndCompanyId(customerIds, companyId).stream()
            .collect(Collectors.toMap(Customer::getId, Customer::getName));

    return overdueInstallments.stream()
        .sorted(
            Comparator.comparing(ReservationInstallment::getDueDate)
                .thenComparing(ReservationInstallment::getInstallmentNumber))
        .map(
            installment -> {
              InstallmentFinancialSummary summary = summariesById.get(installment.getId());
              Reservation res = byId.get(installment.getReservationId());
              UUID customerId = res.getCustomerId();
              long daysOverdue = ChronoUnit.DAYS.between(installment.getDueDate(), today);
              return new OverdueInstallmentResponse(
                  installment.getId(),
                  installment.getReservationId(),
                  res.getReservationNumber(),
                  customerId,
                  customerNamesById.getOrDefault(customerId, ""),
                  installment.getInstallmentNumber(),
                  totalInstallmentsByResId.get(installment.getReservationId()),
                  installment.getDueDate(),
                  daysOverdue,
                  installment.getAmount().setScale(2, RoundingMode.HALF_UP),
                  summary.paidAmount(),
                  summary.outstandingBalance(),
                  summary.status());
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public MonthlyFinancialReportResponse getMonthlyFinancialReport(Integer yearParam) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    int year = yearParam != null ? yearParam : LocalDate.now(clock).getYear();
    if (year < 2000 || year > 2100) {
      throw new BadRequestException("Year must be between 2000 and 2100");
    }

    List<Reservation> activeReservations =
        reservationRepository.findAllByCompanyIdOrderByReservationDateDescCreatedAtDesc(companyId)
            .stream()
            .filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
            .toList();
    List<UUID> activeIds = activeReservations.stream().map(Reservation::getId).toList();
    ConfirmedInstallmentContext installmentContext =
        activeIds.isEmpty()
            ? new ConfirmedInstallmentContext(List.of(), Map.of())
            : loadInstallments(companyId, activeIds);
    List<ReservationPayment> confirmedPayments =
        reservationPaymentRepository.findAllByCompanyIdAndStatusOrderByPaymentDateDescCreatedAtDesc(
            companyId, PaymentStatus.CONFIRMED);

    LocalDate today = LocalDate.now(clock);
    Map<Integer, MonthAccumulator> buckets = new HashMap<>();
    for (int m = 1; m <= 12; m++) {
      buckets.put(m, new MonthAccumulator());
    }

    for (Reservation res : activeReservations) {
      LocalDate utcDate = res.getReservationDate().atOffset(ZoneOffset.UTC).toLocalDate();
      if (utcDate.getYear() == year) {
        MonthAccumulator acc = buckets.get(utcDate.getMonthValue());
        acc.salesCount++;
        acc.totalSalesAmount = acc.totalSalesAmount.add(res.getTotalAmount());
      }
    }

    for (ReservationPayment payment : confirmedPayments) {
      LocalDate utcDate = payment.getPaymentDate().atOffset(ZoneOffset.UTC).toLocalDate();
      if (utcDate.getYear() == year) {
        MonthAccumulator acc = buckets.get(utcDate.getMonthValue());
        acc.receivedPaymentsCount++;
        acc.totalReceivedAmount = acc.totalReceivedAmount.add(payment.getAmount());
      }
    }

    for (ReservationInstallment installment : installmentContext.installments()) {
      if (installment.getDueDate() != null && installment.getDueDate().getYear() == year) {
        InstallmentFinancialSummary summary =
            summarizeInstallment(installment, installmentContext, today);
        MonthAccumulator acc = buckets.get(installment.getDueDate().getMonthValue());
        acc.scheduledInstallmentsAmount =
            acc.scheduledInstallmentsAmount.add(installment.getAmount());
        acc.outstandingInstallmentsAmount =
            acc.outstandingInstallmentsAmount.add(summary.outstandingBalance());
      }
    }

    List<MonthlyFinancialReportItemResponse> months = new ArrayList<>(12);
    BigDecimal annualSales = ZERO;
    BigDecimal annualReceived = ZERO;

    for (int m = 1; m <= 12; m++) {
      MonthAccumulator acc = buckets.get(m);
      BigDecimal monthSales = acc.totalSalesAmount.setScale(2, RoundingMode.HALF_UP);
      BigDecimal monthReceived = acc.totalReceivedAmount.setScale(2, RoundingMode.HALF_UP);
      annualSales = annualSales.add(monthSales);
      annualReceived = annualReceived.add(monthReceived);

      months.add(
          new MonthlyFinancialReportItemResponse(
              year,
              m,
              YearMonth.of(year, m).toString(),
              acc.salesCount,
              monthSales,
              acc.receivedPaymentsCount,
              monthReceived,
              acc.scheduledInstallmentsAmount.setScale(2, RoundingMode.HALF_UP),
              acc.outstandingInstallmentsAmount.setScale(2, RoundingMode.HALF_UP)));
    }

    return new MonthlyFinancialReportResponse(
        year,
        annualSales.setScale(2, RoundingMode.HALF_UP),
        annualReceived.setScale(2, RoundingMode.HALF_UP),
        months);
  }

  @Transactional(readOnly = true)
  public CustomerFinancialHistoryResponse getCustomerFinancialHistory(UUID customerId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(customerId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    List<ReservationResponse> reservations =
        reservationService.listReservations(customerId, null, null);

    long activeCount = 0;
    long cancelledCount = 0;
    BigDecimal totalAmount = ZERO;
    BigDecimal totalPaidAmount = ZERO;
    BigDecimal totalOutstandingBalance = ZERO;
    long overdueInstallmentsCount = 0;
    BigDecimal overdueAmount = ZERO;
    LocalDate today = LocalDate.now(clock);

    for (ReservationResponse res : reservations) {
      if (res.status() == ReservationStatus.CANCELLED) {
        cancelledCount++;
      } else {
        activeCount++;
        totalAmount = totalAmount.add(res.totalAmount());
        totalPaidAmount = totalPaidAmount.add(res.paidAmount());
        totalOutstandingBalance = totalOutstandingBalance.add(res.outstandingBalance());

        for (ReservationInstallmentResponse inst : res.installments()) {
          if (inst.dueDate() != null
              && inst.outstandingBalance().compareTo(ZERO) > 0
              && inst.dueDate().isBefore(today)) {
            overdueInstallmentsCount++;
            overdueAmount = overdueAmount.add(inst.outstandingBalance());
          }
        }
      }
    }

    Map<UUID, ReservationResponse> byId = new HashMap<>();
    Map<UUID, ReservationInstallmentResponse> installmentsById = new HashMap<>();
    for (ReservationResponse res : reservations) {
      byId.put(res.id(), res);
      for (ReservationInstallmentResponse inst : res.installments()) {
        installmentsById.put(inst.id(), inst);
      }
    }

    Set<UUID> resIds = byId.keySet();
    List<ReservationPayment> rawPayments =
        resIds.isEmpty()
            ? List.of()
            : reservationPaymentRepository
                .findAllByCompanyIdAndReservationIdInOrderByPaymentDateDescCreatedAtDesc(
                    companyId, resIds);

    Map<UUID, Reservation> entitiesById =
        resIds.isEmpty()
            ? Map.of()
            : reservationRepository.findAllById(resIds).stream()
                .filter(r -> companyId.equals(r.getCompanyId()))
                .collect(Collectors.toMap(Reservation::getId, r -> r));

    Map<UUID, List<ReservationInstallment>> installmentsByResId =
        resIds.isEmpty()
            ? Map.of()
            : reservationInstallmentRepository
                .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                    companyId, resIds)
                .stream()
                .collect(Collectors.groupingBy(ReservationInstallment::getReservationId));

    Map<UUID, List<ReservationPayment>> paymentsByResId =
        rawPayments.stream().collect(Collectors.groupingBy(ReservationPayment::getReservationId));

    List<UUID> paymentIds = rawPayments.stream().map(ReservationPayment::getId).toList();
    Map<UUID, List<PaymentAllocation>> allocationsByPaymentId =
        paymentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository
                .findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(
                    companyId, paymentIds)
                .stream()
                .collect(Collectors.groupingBy(PaymentAllocation::getPaymentId));

    Map<UUID, BigDecimal> paidByInstallmentId =
        installmentsById.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, installmentsById.keySet());

    Map<UUID, PaymentPosition> positionsByPaymentId = new HashMap<>();
    for (UUID resId : resIds) {
      Reservation entity = entitiesById.get(resId);
      if (entity != null) {
        positionsByPaymentId.putAll(
            PaymentSequenceCalculator.computeForReservation(
                entity,
                installmentsByResId.getOrDefault(resId, List.of()),
                paymentsByResId.getOrDefault(resId, List.of()),
                paidByInstallmentId));
      }
    }

    List<PaymentResponse> payments =
        rawPayments.stream()
            .map(
                p -> {
                  ReservationResponse res = byId.get(p.getReservationId());
                  ReservationInstallmentResponse inst =
                      p.getReservationInstallmentId() != null
                          ? installmentsById.get(p.getReservationInstallmentId())
                          : null;
                  PaymentPosition pos = positionsByPaymentId.get(p.getId());
                  List<br.com.financial.payment.dto.PaymentAllocationItemResponse> allocResponses =
                      allocationsByPaymentId.getOrDefault(p.getId(), List.of()).stream()
                          .map(
                              a -> {
                                ReservationInstallmentResponse aInst =
                                    installmentsById.get(a.getInstallmentId());
                                return new br.com.financial.payment.dto.PaymentAllocationItemResponse(
                                    a.getInstallmentId(),
                                    aInst != null ? aInst.installmentNumber() : null,
                                    a.getAllocatedAmount(),
                                    a.getAllocationOrder());
                              })
                          .toList();
                  return paymentMapper.toResponse(
                      p,
                      p.getReservationId(),
                      res != null ? res.reservationNumber() : null,
                      inst != null ? inst.installmentNumber() : null,
                      inst != null ? inst.totalInstallments() : null,
                      pos != null ? pos.paymentNumber() : null,
                      pos != null ? pos.expectedPayments() : null,
                      allocResponses);
                })
            .toList();

    return new CustomerFinancialHistoryResponse(
        customer.getId(),
        customer.getName(),
        customer.getCpf(),
        customer.getDeletedAt() != null,
        activeCount,
        cancelledCount,
        totalAmount.setScale(2, RoundingMode.HALF_UP),
        totalPaidAmount.setScale(2, RoundingMode.HALF_UP),
        totalOutstandingBalance.setScale(2, RoundingMode.HALF_UP),
        overdueInstallmentsCount,
        overdueAmount.setScale(2, RoundingMode.HALF_UP),
        reservations,
        payments);
  }

  @Transactional(readOnly = true)
  public InventoryReportResponse getInventoryReport(int lowStockThreshold) {
    if (lowStockThreshold < 0) {
      throw new BadRequestException("Low stock threshold cannot be negative");
    }

    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Product> products =
        productRepository.findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(companyId);

    long totalUnitsInStock = 0;
    BigDecimal totalInventoryValue = ZERO;
    long outOfStockCount = 0;
    long lowStockCount = 0;

    List<InventoryReportItemResponse> items =
        products.stream()
            .sorted(
                Comparator.comparing(Product::getQuantity)
                    .thenComparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
            .map(
                product -> {
                  int qty = product.getQuantity();
                  BigDecimal unitPrice = product.getPrice().setScale(2, RoundingMode.HALF_UP);
                  BigDecimal totalValue =
                      unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
                  String stockStatus;
                  if (qty == 0) {
                    stockStatus = "OUT_OF_STOCK";
                  } else if (qty <= lowStockThreshold) {
                    stockStatus = "LOW_STOCK";
                  } else {
                    stockStatus = "IN_STOCK";
                  }
                  return new InventoryReportItemResponse(
                      product.getId(), product.getName(), qty, unitPrice, totalValue, stockStatus);
                })
            .toList();

    for (InventoryReportItemResponse item : items) {
      totalUnitsInStock += item.quantity();
      totalInventoryValue = totalInventoryValue.add(item.totalValue());
      if ("OUT_OF_STOCK".equals(item.stockStatus())) {
        outOfStockCount++;
      } else if ("LOW_STOCK".equals(item.stockStatus())) {
        lowStockCount++;
      }
    }

    return new InventoryReportResponse(
        items.size(),
        totalUnitsInStock,
        totalInventoryValue.setScale(2, RoundingMode.HALF_UP),
        outOfStockCount,
        lowStockCount,
        lowStockThreshold,
        items);
  }

  private ConfirmedInstallmentContext loadInstallments(
      UUID companyId, List<UUID> reservationIds) {
    List<ReservationInstallment> installments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                companyId, reservationIds);
    List<UUID> installmentIds = installments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
            companyId, installmentIds);
    return new ConfirmedInstallmentContext(installments, paidTotals);
  }

  private InstallmentFinancialSummary summarizeInstallment(
      ReservationInstallment installment, ConfirmedInstallmentContext context, LocalDate today) {
    return financialStatusService.calculateInstallmentStatus(
        installment.getAmount(),
        context.paidTotals().getOrDefault(installment.getId(), BigDecimal.ZERO),
        installment.getDueDate(),
        today);
  }

  private record ConfirmedInstallmentContext(
      List<ReservationInstallment> installments, Map<UUID, BigDecimal> paidTotals) {}

  private static final class MonthAccumulator {
    long salesCount = 0;
    BigDecimal totalSalesAmount = ZERO;
    long receivedPaymentsCount = 0;
    BigDecimal totalReceivedAmount = ZERO;
    BigDecimal scheduledInstallmentsAmount = ZERO;
    BigDecimal outstandingInstallmentsAmount = ZERO;
  }
}
