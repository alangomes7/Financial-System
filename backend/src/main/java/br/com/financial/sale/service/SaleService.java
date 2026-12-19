package br.com.financial.sale.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.installment.service.FinancialStatusService;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.installment.service.FinancialStatusService.SaleFinancialSummary;
import br.com.financial.installment.service.InstallmentCalculationService;
import br.com.financial.installment.service.InstallmentCalculationService.GeneratedInstallment;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.sale.dto.CancelSaleRequest;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.dto.UpdateInstallmentScheduleRequest;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleItem;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.mapper.SaleMapper;
import br.com.financial.sale.repository.SaleItemRepository;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.security.AuthenticatedPrincipal;
import br.com.financial.security.PasswordConfirmationService;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class SaleService {

  private final SaleRepository saleRepository;
  private final SaleItemRepository saleItemRepository;
  private final InstallmentRepository installmentRepository;
  private final PaymentRepository paymentRepository;
  private final CompanyRepository companyRepository;
  private final CustomerRepository customerRepository;
  private final ProductRepository productRepository;
  private final SaleCalculationService saleCalculationService;
  private final InstallmentCalculationService installmentCalculationService;
  private final FinancialStatusService financialStatusService;
  private final InventoryService inventoryService;
  private final SaleMapper saleMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final PasswordConfirmationService passwordConfirmationService;
  private final Clock clock;

  @Transactional
  public SaleResponse createSale(CreateSaleRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    companyRepository
        .findByIdForUpdate(companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Company not found"));

    customerRepository
        .findByIdAndCompanyIdAndDeletedAtIsNull(request.customerId(), companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    Set<UUID> requestedProductIds =
        request.items().stream().map(CreateSaleItemRequest::productId).collect(Collectors.toSet());
    List<Product> products =
        productRepository.findAllByIdInAndCompanyIdAndDeletedAtIsNull(
            requestedProductIds, companyId);
    Map<UUID, Product> productsById =
        products.stream().collect(Collectors.toMap(Product::getId, Function.identity()));

    if (productsById.size() != requestedProductIds.size()) {
      throw new ResourceNotFoundException("Product not found");
    }

    BigDecimal discountAmount =
        request.discountAmount() == null
            ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY)
            : request.discountAmount().setScale(2, RoundingMode.UNNECESSARY);

    List<BigDecimal> unitPrices = new ArrayList<>(request.items().size());
    List<BigDecimal> subtotals = new ArrayList<>(request.items().size());
    for (CreateSaleItemRequest itemRequest : request.items()) {
      Product product = productsById.get(itemRequest.productId());
      BigDecimal effectiveUnitPrice =
          itemRequest.unitPrice() != null
              ? itemRequest.unitPrice().setScale(2, RoundingMode.HALF_UP)
              : product.getPrice().setScale(2, RoundingMode.UNNECESSARY);
      unitPrices.add(effectiveUnitPrice);
      subtotals.add(
          saleCalculationService.calculateSubtotal(itemRequest.quantity(), effectiveUnitPrice));
    }

    BigDecimal totalAmount = saleCalculationService.calculateTotal(subtotals, discountAmount);

    List<GeneratedInstallment> schedule =
        installmentCalculationService.generateSchedule(
            totalAmount,
            request.installmentCount(),
            request.firstDueDate(),
            request.installmentIntervalDays(),
            request.paymentDay());

    Sale sale = new Sale();
    sale.setCompanyId(companyId);
    sale.setCustomerId(request.customerId());
    sale.setSaleNumber(saleRepository.findMaxSaleNumberByCompanyId(companyId) + 1);
    sale.setSaleDate(request.saleDate() != null ? request.saleDate() : Instant.now(clock));
    sale.setTotalAmount(totalAmount);
    sale.setDiscountAmount(discountAmount);
    sale.setPaymentDay(resolveStoredPaymentDay(request));
    sale.setNotes(trimToNull(request.notes()));
    sale.setStatus(SaleStatus.DRAFT);
    sale = saleRepository.saveAndFlush(sale);

    List<SaleItem> saleItems = new ArrayList<>(request.items().size());
    for (int i = 0; i < request.items().size(); i++) {
      CreateSaleItemRequest itemRequest = request.items().get(i);
      Product product = productsById.get(itemRequest.productId());
      SaleItem saleItem = new SaleItem();
      saleItem.setCompanyId(companyId);
      saleItem.setSaleId(sale.getId());
      saleItem.setProductId(product.getId());
      saleItem.setProductName(product.getName());
      saleItem.setQuantity(itemRequest.quantity());
      saleItem.setUnitPrice(unitPrices.get(i));
      saleItem.setSubtotal(subtotals.get(i));
      saleItems.add(saleItem);
    }
    saleItems = saleItemRepository.saveAll(saleItems);

    List<Installment> installments = new ArrayList<>(schedule.size());
    for (GeneratedInstallment generated : schedule) {
      Installment installment = new Installment();
      installment.setCompanyId(companyId);
      installment.setSaleId(sale.getId());
      installment.setInstallmentNumber(generated.installmentNumber());
      installment.setAmount(generated.amount());
      installment.setDueDate(generated.dueDate());
      installments.add(installment);
    }
    installments = installmentRepository.saveAll(installments);

    if (request.confirm()) {
      sale = confirmLoadedSale(companyId, sale, saleItems);
    }

    return buildEnrichedResponse(sale, saleItems, installments, Map.of(), LocalDate.now(clock));
  }

  @Transactional
  public SaleResponse recalculateInstallmentSchedule(
      UUID saleId, UpdateInstallmentScheduleRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Sale sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));

    if (sale.getStatus() == SaleStatus.CANCELLED) {
      throw new ConflictException("Cancelled sales cannot have their installment schedule updated");
    }

    List<SaleItem> saleItems =
        saleItemRepository.findAllByCompanyIdAndSaleIdOrderByIdAsc(companyId, saleId);
    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, saleId);
    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, installmentIds);

    List<Installment> openInstallments =
        installments.stream()
            .filter(
                inst -> {
                  BigDecimal paid = paidTotals.getOrDefault(inst.getId(), BigDecimal.ZERO);
                  return paid.compareTo(inst.getAmount()) < 0;
                })
            .toList();

    if (openInstallments.isEmpty()) {
      throw new ConflictException("All installments for this sale are already paid");
    }

    List<LocalDate> newDueDates =
        installmentCalculationService.recalculateMonthlyDueDates(
            openInstallments.size(), request.firstDueDate(), request.paymentDay());

    for (int i = 0; i < openInstallments.size(); i++) {
      openInstallments.get(i).setDueDate(newDueDates.get(i));
    }
    installmentRepository.saveAll(openInstallments);

    sale.setPaymentDay(request.paymentDay());
    sale = saleRepository.save(sale);

    return buildEnrichedResponse(sale, saleItems, installments, paidTotals, LocalDate.now(clock));
  }

  @Transactional
  public SaleResponse confirmSale(UUID saleId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Sale sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));

    if (sale.getStatus() != SaleStatus.DRAFT) {
      throw new ConflictException("Only DRAFT sales can be confirmed");
    }

    List<SaleItem> saleItems =
        saleItemRepository.findAllByCompanyIdAndSaleIdOrderByIdAsc(companyId, saleId);
    sale = confirmLoadedSale(companyId, sale, saleItems);

    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, saleId);
    return buildEnrichedResponseForSingleSale(companyId, sale, saleItems, installments);
  }

  @Transactional
  public SaleResponse cancelSale(UUID saleId) {
    return cancelSale(saleId, null);
  }

  @Transactional
  public SaleResponse cancelSale(UUID saleId, CancelSaleRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    AuthenticatedPrincipal actor =
        passwordConfirmationService.verifyCurrentUserPassword(
            request != null ? request.password() : null);

    Sale sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));

    if (sale.getStatus() == SaleStatus.CANCELLED) {
      throw new ConflictException("Sale is already cancelled");
    }

    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, saleId);
    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    if (!installmentIds.isEmpty()
        && paymentRepository.existsByCompanyIdAndInstallmentIdInAndStatus(
            companyId, installmentIds, PaymentStatus.CONFIRMED)) {
      throw new ConflictException(
          "This sale cannot be canceled because it has confirmed payments. Review the financial history before proceeding.");
    }

    if (request == null || !Boolean.FALSE.equals(request.excludePendingPayments())) {
      BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
      for (Installment inst : installments) {
        if (inst.getOriginalAmount() == null) {
          inst.setOriginalAmount(inst.getAmount());
        }
        inst.setAmount(zero);
      }
      if (!installments.isEmpty()) {
        installmentRepository.saveAll(installments);
      }
    }

    List<SaleItem> saleItems =
        saleItemRepository.findAllByCompanyIdAndSaleIdOrderByIdAsc(companyId, saleId);

    if (sale.getStatus() == SaleStatus.CONFIRMED) {
      inventoryService.restoreStockForSale(companyId, sale.getId(), aggregateQuantities(saleItems));
    }

    Instant now = Instant.now(clock);
    sale.setStatus(SaleStatus.CANCELLED);
    sale.setCancelledAt(now);

    StringBuilder auditEntry = new StringBuilder();
    auditEntry.append("[CANCELLED ").append(now).append(" by ").append(actor.email()).append("]");
    if (request != null && StringUtils.hasText(request.reason())) {
      auditEntry.append(" Reason: ").append(request.reason().trim());
    }
    sale.setNotes(
        StringUtils.hasText(sale.getNotes())
            ? sale.getNotes() + "\n" + auditEntry
            : auditEntry.toString());

    sale = saleRepository.save(sale);

    return buildEnrichedResponse(sale, saleItems, installments, Map.of(), LocalDate.now(clock));
  }

  @Transactional(readOnly = true)
  public SaleResponse getSale(UUID saleId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Sale sale =
        saleRepository
            .findByIdAndCompanyId(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));

    List<SaleItem> saleItems =
        saleItemRepository.findAllByCompanyIdAndSaleIdOrderByIdAsc(companyId, saleId);
    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, saleId);
    return buildEnrichedResponseForSingleSale(companyId, sale, saleItems, installments);
  }

  @Transactional(readOnly = true)
  public List<SaleResponse> listSales(UUID customerId, SaleStatus status) {
    return listSales(customerId, status, false);
  }

  @Transactional(readOnly = true)
  public List<SaleResponse> listSales(
      UUID customerId, SaleStatus status, boolean includeCancelled) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<Sale> sales;
    if (customerId != null && status != null) {
      sales =
          saleRepository.findAllByCompanyIdAndCustomerIdAndStatusOrderBySaleDateDescCreatedAtDesc(
              companyId, customerId, status);
    } else if (customerId != null) {
      sales =
          saleRepository.findAllByCompanyIdAndCustomerIdOrderBySaleDateDescCreatedAtDesc(
              companyId, customerId);
    } else if (status != null) {
      sales =
          saleRepository.findAllByCompanyIdAndStatusOrderBySaleDateDescCreatedAtDesc(
              companyId, status);
    } else {
      sales = saleRepository.findAllByCompanyIdOrderBySaleDateDescCreatedAtDesc(companyId);
    }

    if (status == null && !includeCancelled) {
      sales = sales.stream().filter(s -> s.getStatus() != SaleStatus.CANCELLED).toList();
    }

    if (sales.isEmpty()) {
      return List.of();
    }

    List<UUID> saleIds = sales.stream().map(Sale::getId).toList();
    Map<UUID, List<SaleItem>> itemsBySaleId =
        saleItemRepository.findAllByCompanyIdAndSaleIdInOrderBySaleIdAscIdAsc(companyId, saleIds)
            .stream()
            .collect(Collectors.groupingBy(SaleItem::getSaleId));
    List<Installment> allInstallments =
        installmentRepository.findAllByCompanyIdAndSaleIdInOrderBySaleIdAscInstallmentNumberAsc(
            companyId, saleIds);
    Map<UUID, List<Installment>> installmentsBySaleId =
        allInstallments.stream().collect(Collectors.groupingBy(Installment::getSaleId));

    List<UUID> allInstallmentIds = allInstallments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, allInstallmentIds);
    LocalDate today = LocalDate.now(clock);

    return sales.stream()
        .map(
            sale ->
                buildEnrichedResponse(
                    sale,
                    itemsBySaleId.getOrDefault(sale.getId(), List.of()),
                    installmentsBySaleId.getOrDefault(sale.getId(), List.of()),
                    paidTotals,
                    today))
        .toList();
  }

  private SaleResponse buildEnrichedResponseForSingleSale(
      UUID companyId, Sale sale, List<SaleItem> saleItems, List<Installment> installments) {
    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, installmentIds);
    return buildEnrichedResponse(sale, saleItems, installments, paidTotals, LocalDate.now(clock));
  }

  private SaleResponse buildEnrichedResponse(
      Sale sale,
      List<SaleItem> saleItems,
      List<Installment> installments,
      Map<UUID, BigDecimal> paidTotals,
      LocalDate today) {
    List<InstallmentFinancialSummary> installmentSummaries = new ArrayList<>(installments.size());
    for (Installment installment : installments) {
      installmentSummaries.add(
          financialStatusService.calculateInstallmentStatus(
              installment.getAmount(),
              paidTotals.getOrDefault(installment.getId(), BigDecimal.ZERO),
              installment.getDueDate(),
              today));
    }
    SaleFinancialSummary saleFinancialSummary =
        financialStatusService.calculateSaleStatus(
            sale.getStatus(), sale.getTotalAmount(), installmentSummaries);
    return saleMapper.toResponse(
        sale, saleItems, installments, installmentSummaries, saleFinancialSummary);
  }

  private Sale confirmLoadedSale(UUID companyId, Sale sale, List<SaleItem> saleItems) {
    inventoryService.deductStockForSale(companyId, sale.getId(), aggregateQuantities(saleItems));
    sale.setStatus(SaleStatus.CONFIRMED);
    return saleRepository.save(sale);
  }

  private static Map<UUID, Integer> aggregateQuantities(List<SaleItem> saleItems) {
    Map<UUID, Integer> quantities = new LinkedHashMap<>();
    for (SaleItem item : saleItems) {
      quantities.merge(item.getProductId(), item.getQuantity(), Integer::sum);
    }
    return quantities;
  }

  private static Integer resolveStoredPaymentDay(CreateSaleRequest request) {
    if (request.paymentDay() != null) {
      return request.paymentDay();
    }
    if (request.installmentIntervalDays() == null && request.firstDueDate() != null) {
      int day = request.firstDueDate().getDayOfMonth();
      return day <= InstallmentCalculationService.MAX_PAYMENT_DAY ? day : null;
    }
    return null;
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
