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
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.mapper.PaymentMapper;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.payment.service.PaymentSequenceCalculator;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reconciliation.dto.CustomerReconciliationSummaryResponse;
import br.com.financial.reconciliation.service.PaymentReconciliationService;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.sale.service.SaleService;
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

  private final SaleRepository saleRepository;
  private final InstallmentRepository installmentRepository;
  private final PaymentRepository paymentRepository;
  private final CustomerRepository customerRepository;
  private final ProductRepository productRepository;
  private final FinancialStatusService financialStatusService;
  private final SaleService saleService;
  private final PaymentMapper paymentMapper;
  private final PaymentReconciliationService paymentReconciliationService;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public FinancialSummaryResponse getFinancialSummary() {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<Sale> allSales =
        saleRepository.findAllByCompanyIdOrderBySaleDateDescCreatedAtDesc(companyId);

    long confirmedSalesCount = 0;
    long draftSalesCount = 0;
    long cancelledSalesCount = 0;
    BigDecimal totalSalesAmount = ZERO;
    List<UUID> confirmedSaleIds = new ArrayList<>();

    for (Sale sale : allSales) {
      switch (sale.getStatus()) {
        case CONFIRMED -> {
          confirmedSalesCount++;
          totalSalesAmount = totalSalesAmount.add(sale.getTotalAmount());
          confirmedSaleIds.add(sale.getId());
        }
        case DRAFT -> draftSalesCount++;
        case CANCELLED -> cancelledSalesCount++;
      }
    }

    List<Payment> confirmedPayments =
        paymentRepository.findAllByCompanyIdAndStatusOrderByPaymentDateDescCreatedAtDesc(
            companyId, PaymentStatus.CONFIRMED);
    BigDecimal totalReceivedPayments =
        confirmedPayments.stream()
            .map(Payment::getAmount)
            .reduce(ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.UNNECESSARY);

    BigDecimal totalOutstandingBalance = ZERO;
    long overdueInstallmentsCount = 0;
    BigDecimal overdueAmount = ZERO;

    if (!confirmedSaleIds.isEmpty()) {
      ConfirmedInstallmentContext context =
          loadConfirmedInstallments(companyId, confirmedSaleIds);
      LocalDate today = LocalDate.now(clock);

      for (Installment installment : context.installments()) {
        InstallmentFinancialSummary summary = summarizeInstallment(installment, context, today);
        totalOutstandingBalance = totalOutstandingBalance.add(summary.outstandingBalance());
        if (summary.overdue()) {
          overdueInstallmentsCount++;
          overdueAmount = overdueAmount.add(summary.outstandingBalance());
        }
      }
    }

    return new FinancialSummaryResponse(
        confirmedSalesCount,
        draftSalesCount,
        cancelledSalesCount,
        totalSalesAmount.setScale(2, RoundingMode.UNNECESSARY),
        confirmedPayments.size(),
        totalReceivedPayments,
        totalOutstandingBalance.setScale(2, RoundingMode.UNNECESSARY),
        overdueInstallmentsCount,
        overdueAmount.setScale(2, RoundingMode.UNNECESSARY));
  }

  @Transactional(readOnly = true)
  public List<OverdueInstallmentResponse> getOverdueInstallments() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Sale> confirmedSales =
        saleRepository.findAllByCompanyIdAndStatusOrderBySaleDateDescCreatedAtDesc(
            companyId, SaleStatus.CONFIRMED);

    if (confirmedSales.isEmpty()) {
      return List.of();
    }

    Map<UUID, Sale> salesBySaleId =
        confirmedSales.stream().collect(Collectors.toMap(Sale::getId, s -> s));
    ConfirmedInstallmentContext context =
        loadConfirmedInstallments(companyId, salesBySaleId.keySet().stream().toList());
    Map<UUID, Integer> totalInstallmentsBySaleId =
        context.installments().stream()
            .collect(
                Collectors.groupingBy(
                    Installment::getSaleId, Collectors.summingInt(ignored -> 1)));

    if (context.installments().isEmpty()) {
      return List.of();
    }

    LocalDate today = LocalDate.now(clock);
    List<Installment> overdueInstallments = new ArrayList<>();
    Map<UUID, InstallmentFinancialSummary> summariesById = new HashMap<>();

    for (Installment installment : context.installments()) {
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
            .map(i -> salesBySaleId.get(i.getSaleId()).getCustomerId())
            .collect(Collectors.toSet());
    Map<UUID, String> customerNamesById =
        customerRepository.findAllByIdInAndCompanyId(customerIds, companyId).stream()
            .collect(Collectors.toMap(Customer::getId, Customer::getName));

    return overdueInstallments.stream()
        .sorted(
            Comparator.comparing(Installment::getDueDate)
                .thenComparing(Installment::getInstallmentNumber))
        .map(
            installment -> {
              InstallmentFinancialSummary summary = summariesById.get(installment.getId());
              Sale sale = salesBySaleId.get(installment.getSaleId());
              UUID customerId = sale.getCustomerId();
              long daysOverdue = ChronoUnit.DAYS.between(installment.getDueDate(), today);
              return new OverdueInstallmentResponse(
                  installment.getId(),
                  installment.getSaleId(),
                  sale.getSaleNumber(),
                  customerId,
                  customerNamesById.getOrDefault(customerId, ""),
                  installment.getInstallmentNumber(),
                  totalInstallmentsBySaleId.get(installment.getSaleId()),
                  installment.getDueDate(),
                  daysOverdue,
                  installment.getAmount().setScale(2, RoundingMode.UNNECESSARY),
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

    List<Sale> confirmedSales =
        saleRepository.findAllByCompanyIdAndStatusOrderBySaleDateDescCreatedAtDesc(
            companyId, SaleStatus.CONFIRMED);
    List<UUID> confirmedSaleIds = confirmedSales.stream().map(Sale::getId).toList();
    ConfirmedInstallmentContext installmentContext =
        confirmedSaleIds.isEmpty()
            ? new ConfirmedInstallmentContext(List.of(), Map.of())
            : loadConfirmedInstallments(companyId, confirmedSaleIds);
    List<Payment> confirmedPayments =
        paymentRepository.findAllByCompanyIdAndStatusOrderByPaymentDateDescCreatedAtDesc(
            companyId, PaymentStatus.CONFIRMED);

    LocalDate today = LocalDate.now(clock);
    Map<Integer, MonthAccumulator> buckets = new HashMap<>();
    for (int m = 1; m <= 12; m++) {
      buckets.put(m, new MonthAccumulator());
    }

    for (Sale sale : confirmedSales) {
      LocalDate utcDate = sale.getSaleDate().atOffset(ZoneOffset.UTC).toLocalDate();
      if (utcDate.getYear() == year) {
        MonthAccumulator acc = buckets.get(utcDate.getMonthValue());
        acc.salesCount++;
        acc.totalSalesAmount = acc.totalSalesAmount.add(sale.getTotalAmount());
      }
    }

    for (Payment payment : confirmedPayments) {
      LocalDate utcDate = payment.getPaymentDate().atOffset(ZoneOffset.UTC).toLocalDate();
      if (utcDate.getYear() == year) {
        MonthAccumulator acc = buckets.get(utcDate.getMonthValue());
        acc.receivedPaymentsCount++;
        acc.totalReceivedAmount = acc.totalReceivedAmount.add(payment.getAmount());
      }
    }

    for (Installment installment : installmentContext.installments()) {
      if (installment.getDueDate().getYear() == year) {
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
      BigDecimal monthSales = acc.totalSalesAmount.setScale(2, RoundingMode.UNNECESSARY);
      BigDecimal monthReceived = acc.totalReceivedAmount.setScale(2, RoundingMode.UNNECESSARY);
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
              acc.scheduledInstallmentsAmount.setScale(2, RoundingMode.UNNECESSARY),
              acc.outstandingInstallmentsAmount.setScale(2, RoundingMode.UNNECESSARY)));
    }

    return new MonthlyFinancialReportResponse(
        year,
        annualSales.setScale(2, RoundingMode.UNNECESSARY),
        annualReceived.setScale(2, RoundingMode.UNNECESSARY),
        months);
  }

  @Transactional(readOnly = true)
  public CustomerFinancialHistoryResponse getCustomerFinancialHistory(UUID customerId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(customerId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    List<SaleResponse> sales = saleService.listSales(customerId, null);

    long confirmedSalesCount = 0;
    long cancelledSalesCount = 0;
    BigDecimal totalSalesAmount = ZERO;
    BigDecimal totalPaidAmount = ZERO;
    BigDecimal totalOutstandingBalance = ZERO;
    long overdueInstallmentsCount = 0;
    BigDecimal overdueAmount = ZERO;
    List<UUID> allInstallmentIds = new ArrayList<>();

    for (SaleResponse sale : sales) {
      if (sale.status() == SaleStatus.CONFIRMED) {
        confirmedSalesCount++;
        totalSalesAmount = totalSalesAmount.add(sale.totalAmount());
        totalPaidAmount = totalPaidAmount.add(sale.paidAmount());
        totalOutstandingBalance = totalOutstandingBalance.add(sale.outstandingBalance());

        for (InstallmentResponse installment : sale.installments()) {
          if (installment.overdue()) {
            overdueInstallmentsCount++;
            overdueAmount = overdueAmount.add(installment.outstandingBalance());
          }
        }
      } else if (sale.status() == SaleStatus.CANCELLED) {
        cancelledSalesCount++;
      }

      for (InstallmentResponse installment : sale.installments()) {
        allInstallmentIds.add(installment.id());
      }
    }

    Map<UUID, InstallmentResponse> installmentsById = new HashMap<>();
    for (SaleResponse sale : sales) {
      for (InstallmentResponse installment : sale.installments()) {
        installmentsById.put(installment.id(), installment);
      }
    }

    List<Payment> rawPayments =
        allInstallmentIds.isEmpty()
            ? List.of()
            : paymentRepository
                .findAllByCompanyIdAndInstallmentIdInOrderByPaymentDateDescCreatedAtDesc(
                    companyId, allInstallmentIds);

    Map<UUID, List<Installment>> installmentsBySaleId =
        sales.isEmpty()
            ? Map.of()
            : installmentRepository
                .findAllByCompanyIdAndSaleIdInOrderBySaleIdAscInstallmentNumberAsc(
                    companyId, sales.stream().map(SaleResponse::id).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.groupingBy(Installment::getSaleId));

    Map<UUID, List<Payment>> paymentsBySaleId = new HashMap<>();
    for (Payment p : rawPayments) {
      InstallmentResponse inst = installmentsById.get(p.getInstallmentId());
      if (inst != null) {
        paymentsBySaleId.computeIfAbsent(inst.saleId(), ignored -> new ArrayList<>()).add(p);
      }
    }

    Map<UUID, PaymentPosition> positionsByPaymentId = new HashMap<>();
    for (SaleResponse sale : sales) {
      positionsByPaymentId.putAll(
          PaymentSequenceCalculator.computeForSale(
              installmentsBySaleId.getOrDefault(sale.id(), List.of()),
              paymentsBySaleId.getOrDefault(sale.id(), List.of())));
    }

    List<PaymentResponse> payments =
        rawPayments.stream()
            .map(
                p -> {
                  InstallmentResponse inst = installmentsById.get(p.getInstallmentId());
                  if (inst == null) {
                    return paymentMapper.toResponse(p);
                  }
                  PaymentPosition pos = positionsByPaymentId.get(p.getId());
                  return paymentMapper.toResponse(
                      p,
                      inst.saleId(),
                      inst.saleNumber(),
                      inst.installmentNumber(),
                      inst.totalInstallments(),
                      pos != null ? pos.paymentNumber() : null,
                      pos != null ? pos.expectedPayments() : null);
                })
            .toList();

    CustomerReconciliationSummaryResponse reconciliation =
        paymentReconciliationService.buildCustomerSummary(companyId, customer.getId());

    return new CustomerFinancialHistoryResponse(
        customer.getId(),
        customer.getName(),
        customer.getCpf(),
        customer.getDeletedAt() != null,
        confirmedSalesCount,
        cancelledSalesCount,
        totalSalesAmount.setScale(2, RoundingMode.HALF_UP),
        totalPaidAmount.setScale(2, RoundingMode.HALF_UP),
        totalOutstandingBalance.setScale(2, RoundingMode.HALF_UP),
        overdueInstallmentsCount,
        overdueAmount.setScale(2, RoundingMode.HALF_UP),
        sales,
        payments,
        reconciliation.totalAvailableCredits(),
        reconciliation.totalOutstandingDebits(),
        reconciliation.credits(),
        reconciliation.debits(),
        reconciliation.adjustments());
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
                  BigDecimal unitPrice = product.getPrice().setScale(2, RoundingMode.UNNECESSARY);
                  BigDecimal totalValue =
                      unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.UNNECESSARY);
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
        totalInventoryValue.setScale(2, RoundingMode.UNNECESSARY),
        outOfStockCount,
        lowStockCount,
        lowStockThreshold,
        items);
  }

  private ConfirmedInstallmentContext loadConfirmedInstallments(
      UUID companyId, List<UUID> confirmedSaleIds) {
    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdInOrderBySaleIdAscInstallmentNumberAsc(
            companyId, confirmedSaleIds);
    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, installmentIds);
    return new ConfirmedInstallmentContext(installments, paidTotals);
  }

  private InstallmentFinancialSummary summarizeInstallment(
      Installment installment, ConfirmedInstallmentContext context, LocalDate today) {
    return financialStatusService.calculateInstallmentStatus(
        installment.getAmount(),
        context.paidTotals().getOrDefault(installment.getId(), BigDecimal.ZERO),
        installment.getDueDate(),
        today);
  }

  private record ConfirmedInstallmentContext(
      List<Installment> installments, Map<UUID, BigDecimal> paidTotals) {}

  private static final class MonthAccumulator {
    long salesCount = 0;
    BigDecimal totalSalesAmount = ZERO;
    long receivedPaymentsCount = 0;
    BigDecimal totalReceivedAmount = ZERO;
    BigDecimal scheduledInstallmentsAmount = ZERO;
    BigDecimal outstandingInstallmentsAmount = ZERO;
  }
}
