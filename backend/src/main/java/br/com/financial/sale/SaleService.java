package br.com.financial.sale;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.product.InventoryMovementModel;
import br.com.financial.product.InventoryMovementRepository;
import br.com.financial.product.ProductKind;
import br.com.financial.product.ProductModel;
import br.com.financial.product.ProductRepository;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleService {

  private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");

  private final SaleRepository saleRepository;
  private final SaleItemRepository saleItemRepository;
  private final SaleInstallmentScheduleRepository scheduleRepository;
  private final AccountReceivableRepository receivableRepository;
  private final PaymentRepository paymentRepository;
  private final PaymentAllocationRepository allocationRepository;
  private final WriteOffRepository writeOffRepository;
  private final CustomerRepository customerRepository;
  private final ProductRepository productRepository;
  private final InventoryMovementRepository movementRepository;
  private final AuditService auditService;

  public SaleService(
      SaleRepository saleRepository,
      SaleItemRepository saleItemRepository,
      SaleInstallmentScheduleRepository scheduleRepository,
      AccountReceivableRepository receivableRepository,
      PaymentRepository paymentRepository,
      PaymentAllocationRepository allocationRepository,
      WriteOffRepository writeOffRepository,
      CustomerRepository customerRepository,
      ProductRepository productRepository,
      InventoryMovementRepository movementRepository,
      AuditService auditService) {
    this.saleRepository = saleRepository;
    this.saleItemRepository = saleItemRepository;
    this.scheduleRepository = scheduleRepository;
    this.receivableRepository = receivableRepository;
    this.paymentRepository = paymentRepository;
    this.allocationRepository = allocationRepository;
    this.writeOffRepository = writeOffRepository;
    this.customerRepository = customerRepository;
    this.productRepository = productRepository;
    this.movementRepository = movementRepository;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public Page<SaleResponse> getSales(
      UUID companyId, String search, UUID customerId, SaleStatus statusFilter, Pageable pageable) {
    LocalDate today = businessToday();
    SaleStatus persistedStatus = statusFilter == SaleStatus.OVERDUE ? null : statusFilter;
    Boolean overdue = statusFilter == SaleStatus.OVERDUE ? Boolean.TRUE : null;
    return saleRepository
        .searchSales(
            companyId,
            normalizeOptional(search),
            customerId,
            persistedStatus,
            overdue,
            today,
            pageable)
        .map(sale -> toSaleResponse(companyId, sale, today));
  }

  @Transactional(readOnly = true)
  public SaleResponse getSaleById(UUID companyId, UUID id) {
    SaleModel sale =
        saleRepository
            .findWithCustomerByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + id));
    return toSaleResponse(companyId, sale, businessToday());
  }

  @Transactional(readOnly = true)
  public List<AccountReceivableResponse> getSaleReceivables(UUID companyId, UUID saleId) {
    if (!saleRepository.existsByIdAndCompanyId(saleId, companyId)) {
      throw new ResourceNotFoundException("Sale not found with ID: " + saleId);
    }
    LocalDate today = businessToday();
    List<AccountReceivableModel> receivables =
        receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId);
    Map<UUID, List<PaymentAllocationModel>> allocationsByReceivable =
        allocationRepository
            .findByCompanyIdAndReceivableSaleIdOrderByCreatedAtDesc(companyId, saleId)
            .stream()
            .collect(Collectors.groupingBy(a -> a.getReceivable().getId()));
    Map<UUID, WriteOffModel> writeOffByReceivable =
        writeOffRepository.findByCompanyIdAndReceivableSaleId(companyId, saleId).stream()
            .collect(Collectors.toMap(w -> w.getReceivable().getId(), w -> w));

    return receivables.stream()
        .map(
            receivable ->
                toReceivableResponse(
                    receivable,
                    allocationsByReceivable.getOrDefault(receivable.getId(), List.of()),
                    writeOffByReceivable.get(receivable.getId()),
                    today))
        .toList();
  }

  @Transactional(readOnly = true)
  public Page<AccountReceivableResponse> getReceivables(
      UUID companyId,
      String search,
      UUID customerId,
      UUID saleId,
      ReceivableStatus statusFilter,
      LocalDate dueFrom,
      LocalDate dueTo,
      Pageable pageable) {
    LocalDate today = businessToday();
    ReceivableStatus persistedStatus =
        statusFilter == ReceivableStatus.OVERDUE ? null : statusFilter;
    Boolean overdue = statusFilter == ReceivableStatus.OVERDUE ? Boolean.TRUE : null;
    Boolean nonOverdueOpen = statusFilter == ReceivableStatus.OPEN ? Boolean.TRUE : null;

    return receivableRepository
        .searchReceivables(
            companyId,
            normalizeOptional(search),
            customerId,
            saleId,
            persistedStatus,
            overdue,
            nonOverdueOpen,
            dueFrom,
            dueTo,
            today,
            pageable)
        .map(
            receivable ->
                toReceivableResponse(
                    receivable,
                    allocationRepository.findByCompanyIdAndReceivableIdOrderByCreatedAtDesc(
                        companyId, receivable.getId()),
                    writeOffRepository
                        .findByCompanyIdAndReceivableId(companyId, receivable.getId())
                        .orElse(null),
                    today));
  }

  @Transactional(readOnly = true)
  public AccountReceivableResponse getReceivableById(UUID companyId, UUID id) {
    AccountReceivableModel receivable =
        receivableRepository
            .findWithSaleAndCustomerByIdAndCompanyId(id, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Receivable not found with ID: " + id));
    return toReceivableResponse(
        receivable,
        allocationRepository.findByCompanyIdAndReceivableIdOrderByCreatedAtDesc(companyId, id),
        writeOffRepository.findByCompanyIdAndReceivableId(companyId, id).orElse(null),
        businessToday());
  }

  @Transactional
  public SaleResponse createSale(UUID companyId, SaleRequest request, UUID actorId) {
    CustomerModel customer = findActiveCustomer(companyId, request.customerId());
    LocalDate saleDate = request.saleDate() != null ? request.saleDate() : businessToday();
    boolean confirmImmediately =
        request.confirmImmediately() == null || request.confirmImmediately();

    List<PreparedSaleItem> preparedItems = prepareItems(companyId, request.items());
    BigDecimal subtotal =
        preparedItems.stream()
            .map(PreparedSaleItem::grossAmount)
            .reduce(ZERO_MONEY, BigDecimal::add);
    BigDecimal itemDiscountTotal =
        preparedItems.stream().map(PreparedSaleItem::discount).reduce(ZERO_MONEY, BigDecimal::add);
    BigDecimal netItemsTotal = subtotal.subtract(itemDiscountTotal);

    BigDecimal saleDiscount = scaleMoney(request.saleDiscount());
    if (saleDiscount.compareTo(netItemsTotal) > 0) {
      throw new BusinessRuleException(
          "Sale discount cannot exceed net items total (" + netItemsTotal + ").");
    }
    BigDecimal additionalCharges = scaleMoney(request.additionalCharges());
    BigDecimal totalAmount = netItemsTotal.subtract(saleDiscount).add(additionalCharges);
    if (totalAmount.compareTo(ZERO_MONEY) <= 0) {
      throw new BusinessRuleException("Sale total must be greater than zero.");
    }

    List<PreparedInstallment> preparedSchedule =
        prepareInstallmentSchedule(request, saleDate, totalAmount);

    SaleModel sale = new SaleModel();
    sale.setCompanyId(companyId);
    sale.setCustomer(customer);
    sale.setSaleDate(saleDate);
    sale.setStatus(SaleStatus.DRAFT);
    sale.setSubtotalAmount(subtotal);
    sale.setItemDiscountTotal(itemDiscountTotal);
    sale.setSaleDiscount(saleDiscount);
    sale.setAdditionalCharges(additionalCharges);
    sale.setTotalAmount(totalAmount);
    sale.setNotes(normalizeOptional(request.notes()));
    sale.setCreatedBy(actorId);
    sale.setUpdatedBy(actorId);

    SaleModel savedSale = saleRepository.save(sale);

    List<SaleItemModel> savedItems = new ArrayList<>();
    for (PreparedSaleItem prepared : preparedItems) {
      SaleItemModel item = new SaleItemModel();
      item.setCompanyId(companyId);
      item.setSale(savedSale);
      item.setProduct(prepared.product());
      item.setKind(ProductKind.PRODUCT);
      item.setCode(null);
      item.setDescription(prepared.product().getName());
      item.setUnit(null);
      item.setQuantity(prepared.quantity());
      item.setUnitPrice(prepared.unitPrice());
      item.setGrossAmount(prepared.grossAmount());
      item.setDiscount(prepared.discount());
      item.setNetAmount(prepared.netAmount());
      savedItems.add(saleItemRepository.save(item));
    }

    List<SaleInstallmentScheduleModel> savedSchedules = new ArrayList<>();
    for (PreparedInstallment inst : preparedSchedule) {
      SaleInstallmentScheduleModel schedule = new SaleInstallmentScheduleModel();
      schedule.setCompanyId(companyId);
      schedule.setSale(savedSale);
      schedule.setInstallmentNumber(inst.installmentNumber());
      schedule.setInstallmentCount(inst.installmentCount());
      schedule.setDueDate(inst.dueDate());
      schedule.setAmount(inst.amount());
      savedSchedules.add(scheduleRepository.save(schedule));
    }

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.SALE_CREATED,
        "SALE",
        savedSale.getId());

    if (confirmImmediately) {
      confirmDraftSaleInternal(companyId, savedSale, savedItems, savedSchedules, actorId);
    }

    return toSaleResponse(companyId, savedSale, businessToday());
  }

  @Transactional
  public SaleResponse confirmSale(UUID companyId, UUID saleId, UUID actorId) {
    SaleModel sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));

    if (sale.getStatus() != SaleStatus.DRAFT) {
      throw new BusinessRuleException(
          "Invalid sale state transition: only DRAFT sales can be confirmed (current status: "
              + sale.getStatus()
              + ").");
    }

    if (!sale.getCustomer().isActive()) {
      throw new BusinessRuleException("Cannot confirm sale for an inactive customer.");
    }

    List<SaleItemModel> items =
        saleItemRepository.findByCompanyIdAndSaleIdOrderByCreatedAtAsc(companyId, saleId);
    List<SaleInstallmentScheduleModel> schedules =
        scheduleRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId);
    if (schedules.isEmpty()) {
      throw new BusinessRuleException("Sale has no installment schedule to generate receivables.");
    }

    confirmDraftSaleInternal(companyId, sale, items, schedules, actorId);
    return toSaleResponse(companyId, sale, businessToday());
  }

  @Transactional
  public SaleResponse adjustInstallments(
      UUID companyId, UUID saleId, InstallmentAdjustmentRequest request, UUID actorId) {
    SaleModel sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));
    if (sale.getStatus() == SaleStatus.CANCELLED
        || sale.getStatus() == SaleStatus.REFUNDED
        || sale.getStatus() == SaleStatus.PAID) {
      throw new BusinessRuleException("Installments cannot be changed for this sale status.");
    }

    Map<Integer, BigDecimal> requestedBalances = new HashMap<>();
    for (InstallmentBalanceAdjustment installment : request.installments()) {
      if (requestedBalances.put(
              installment.installmentNumber(), scaleMoney(installment.outstandingAmount()))
          != null) {
        throw new BusinessRuleException("An installment number may only be provided once.");
      }
    }

    List<SaleInstallmentScheduleModel> schedules =
        scheduleRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId);
    if (sale.getStatus() == SaleStatus.DRAFT) {
      if (requestedBalances.size() != schedules.size()) {
        throw new BusinessRuleException("Provide an amount for every planned installment.");
      }
      BigDecimal requestedTotal = ZERO_MONEY;
      for (SaleInstallmentScheduleModel schedule : schedules) {
        BigDecimal amount = requestedBalances.get(schedule.getInstallmentNumber());
        if (amount == null || amount.compareTo(ZERO_MONEY) <= 0) {
          throw new BusinessRuleException("Every planned installment must have a positive amount.");
        }
        schedule.setAmount(amount);
        requestedTotal = requestedTotal.add(amount);
      }
      if (requestedTotal.compareTo(sale.getTotalAmount()) != 0) {
        throw new BusinessRuleException("Installment amounts must equal the original sale total.");
      }
      scheduleRepository.saveAll(schedules);
    } else {
      List<AccountReceivableModel> receivables =
          receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
              companyId, saleId);
      List<AccountReceivableModel> adjustable =
          receivables.stream()
              .filter(
                  r ->
                      r.getStatus() == ReceivableStatus.OPEN
                          || r.getStatus() == ReceivableStatus.PARTIALLY_PAID)
              .toList();
      if (adjustable.isEmpty() || requestedBalances.size() != adjustable.size()) {
        throw new BusinessRuleException(
            "Provide new outstanding amounts for every unpaid installment.");
      }
      BigDecimal requestedTotal = ZERO_MONEY;
      BigDecimal currentOutstanding = ZERO_MONEY;
      for (AccountReceivableModel receivable : adjustable) {
        BigDecimal amount = requestedBalances.get(receivable.getInstallmentNumber());
        if (amount == null || amount.compareTo(ZERO_MONEY) <= 0) {
          throw new BusinessRuleException(
              "Each unpaid installment must retain a positive balance.");
        }
        requestedTotal = requestedTotal.add(amount);
        currentOutstanding = currentOutstanding.add(receivable.getOutstandingAmount());
      }
      if (requestedTotal.compareTo(currentOutstanding) != 0) {
        throw new BusinessRuleException(
            "Adjusted installments must equal the current sale balance of "
                + currentOutstanding
                + ".");
      }

      Map<Integer, SaleInstallmentScheduleModel> schedulesByNumber =
          schedules.stream()
              .collect(
                  Collectors.toMap(
                      SaleInstallmentScheduleModel::getInstallmentNumber, schedule -> schedule));
      for (AccountReceivableModel receivable : adjustable) {
        BigDecimal remaining = requestedBalances.get(receivable.getInstallmentNumber());
        BigDecimal revisedAmount = receivable.getAllocatedAmount().add(remaining);
        receivable.setOriginalAmount(revisedAmount);
        receivable.setOutstandingAmount(remaining);
        receivable.setStatus(
            receivable.getAllocatedAmount().compareTo(ZERO_MONEY) > 0
                ? ReceivableStatus.PARTIALLY_PAID
                : ReceivableStatus.OPEN);
        receivable.setUpdatedBy(actorId);
        receivableRepository.save(receivable);

        SaleInstallmentScheduleModel schedule =
            schedulesByNumber.get(receivable.getInstallmentNumber());
        if (schedule == null) {
          throw new BusinessRuleException("Sale installment schedule is inconsistent.");
        }
        schedule.setAmount(revisedAmount);
        scheduleRepository.save(schedule);
      }
    }

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.SALE_INSTALLMENTS_ADJUSTED,
        "SALE",
        saleId);
    return toSaleResponse(companyId, sale, businessToday());
  }

  private void confirmDraftSaleInternal(
      UUID companyId,
      SaleModel sale,
      List<SaleItemModel> items,
      List<SaleInstallmentScheduleModel> schedules,
      UUID actorId) {
    Map<UUID, BigDecimal> requiredProductQuantities = new HashMap<>();
    for (SaleItemModel item : items) {
      if (item.getKind() == ProductKind.PRODUCT) {
        requiredProductQuantities.merge(
            item.getProduct().getId(), item.getQuantity(), BigDecimal::add);
      }
    }

    List<UUID> sortedProductIds =
        requiredProductQuantities.keySet().stream().sorted(Comparator.naturalOrder()).toList();
    for (UUID productId : sortedProductIds) {
      ProductModel lockedProduct =
          productRepository
              .findByIdAndCompanyIdForUpdate(productId, companyId)
              .orElseThrow(
                  () -> new ResourceNotFoundException("Product not found with ID: " + productId));
      if (!lockedProduct.isActive()) {
        throw new BusinessRuleException(
            "Cannot confirm sale with inactive product: " + lockedProduct.getName());
      }
      BigDecimal requiredQty = requiredProductQuantities.get(productId);
      BigDecimal available =
          lockedProduct.getQuantityOnHand() == null
              ? BigDecimal.ZERO
              : lockedProduct.getQuantityOnHand();
      if (available.compareTo(requiredQty) < 0) {
        throw new BusinessRuleException(
            "Insufficient stock for product '"
                + lockedProduct.getName()
                + "': available "
                + available.toPlainString()
                + ", required "
                + requiredQty.toPlainString()
                + ".");
      }
      lockedProduct.setQuantityOnHand(available.subtract(requiredQty));
      productRepository.save(lockedProduct);

      InventoryMovementModel movement =
          movementRepository.save(
              new InventoryMovementModel(
                  lockedProduct, requiredQty.negate(), "Sale " + sale.getId(), actorId));
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.INVENTORY_MOVEMENT_CREATED,
          "INVENTORY_MOVEMENT",
          movement.getId());
    }

    sale.setStatus(SaleStatus.PENDING);
    sale.setUpdatedBy(actorId);
    saleRepository.save(sale);

    for (SaleInstallmentScheduleModel schedule : schedules) {
      AccountReceivableModel receivable = new AccountReceivableModel();
      receivable.setCompanyId(companyId);
      receivable.setSale(sale);
      receivable.setCustomer(sale.getCustomer());
      receivable.setInstallmentNumber(schedule.getInstallmentNumber());
      receivable.setInstallmentCount(schedule.getInstallmentCount());
      receivable.setOriginalAmount(schedule.getAmount());
      receivable.setAllocatedAmount(ZERO_MONEY);
      receivable.setOutstandingAmount(schedule.getAmount());
      receivable.setDueDate(schedule.getDueDate());
      receivable.setStatus(ReceivableStatus.OPEN);
      receivable.setCreatedBy(actorId);
      receivable.setUpdatedBy(actorId);
      AccountReceivableModel savedReceivable = receivableRepository.save(receivable);
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.RECEIVABLE_CREATED,
          "RECEIVABLE",
          savedReceivable.getId());
    }

    auditService.record(
        companyId, actorId, AccountType.COMPANY, AuditAction.SALE_CONFIRMED, "SALE", sale.getId());
  }

  @Transactional
  public SaleResponse cancelSale(UUID companyId, UUID saleId, ReasonRequest request, UUID actorId) {
    SaleModel sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));

    if (sale.getStatus() == SaleStatus.CANCELLED) {
      throw new BusinessRuleException("Invalid sale state transition: sale is already CANCELLED.");
    }
    if (sale.getStatus() == SaleStatus.PAID || sale.getStatus() == SaleStatus.REFUNDED) {
      throw new BusinessRuleException(
          "Invalid sale state transition: cannot cancel a sale in status "
              + sale.getStatus()
              + ".");
    }

    String reason = request.reason().trim();
    Instant now = Instant.now();

    if (sale.getStatus() != SaleStatus.DRAFT) {
      List<AccountReceivableModel> receivables =
          receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
              companyId, saleId);
      boolean hasPaymentsOrWriteOffs =
          receivables.stream()
              .anyMatch(
                  r ->
                      r.getAllocatedAmount().compareTo(ZERO_MONEY) > 0
                          || r.getStatus() == ReceivableStatus.PAID
                          || r.getStatus() == ReceivableStatus.PARTIALLY_PAID
                          || r.getStatus() == ReceivableStatus.WRITTEN_OFF);
      if (hasPaymentsOrWriteOffs) {
        throw new BusinessRuleException(
            "Invalid sale state transition: cannot cancel a sale that already has payments or write-offs.");
      }

      for (AccountReceivableModel receivable : receivables) {
        if (receivable.getStatus() != ReceivableStatus.CANCELLED) {
          receivable.setStatus(ReceivableStatus.CANCELLED);
          receivable.setOutstandingAmount(ZERO_MONEY);
          receivable.setCancellationReason(reason);
          receivable.setCancelledAt(now);
          receivable.setCancelledBy(actorId);
          receivable.setUpdatedBy(actorId);
          receivableRepository.save(receivable);
          auditService.record(
              companyId,
              actorId,
              AccountType.COMPANY,
              AuditAction.RECEIVABLE_CANCELLED,
              "RECEIVABLE",
              receivable.getId());
        }
      }

      List<SaleItemModel> items =
          saleItemRepository.findByCompanyIdAndSaleIdOrderByCreatedAtAsc(companyId, saleId);
      Map<UUID, BigDecimal> productQuantitiesToRestore = new HashMap<>();
      for (SaleItemModel item : items) {
        if (item.getKind() == ProductKind.PRODUCT) {
          productQuantitiesToRestore.merge(
              item.getProduct().getId(), item.getQuantity(), BigDecimal::add);
        }
      }
      List<UUID> sortedProductIds =
          productQuantitiesToRestore.keySet().stream().sorted(Comparator.naturalOrder()).toList();
      for (UUID productId : sortedProductIds) {
        ProductModel lockedProduct =
            productRepository
                .findByIdAndCompanyIdForUpdate(productId, companyId)
                .orElseThrow(
                    () -> new ResourceNotFoundException("Product not found with ID: " + productId));
        BigDecimal restoreQty = productQuantitiesToRestore.get(productId);
        lockedProduct.setQuantityOnHand(lockedProduct.getQuantityOnHand().add(restoreQty));
        productRepository.save(lockedProduct);

        String movementReason = "Sale cancelled " + sale.getId() + ": " + reason;
        if (movementReason.length() > 500) {
          movementReason = movementReason.substring(0, 500);
        }
        InventoryMovementModel movement =
            movementRepository.save(
                new InventoryMovementModel(lockedProduct, restoreQty, movementReason, actorId));
        auditService.record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.INVENTORY_MOVEMENT_CREATED,
            "INVENTORY_MOVEMENT",
            movement.getId());
      }
    }

    sale.setStatus(SaleStatus.CANCELLED);
    sale.setCancellationReason(reason);
    sale.setCancelledAt(now);
    sale.setCancelledBy(actorId);
    sale.setUpdatedBy(actorId);
    saleRepository.save(sale);
    auditService.record(
        companyId, actorId, AccountType.COMPANY, AuditAction.SALE_CANCELLED, "SALE", sale.getId());

    return toSaleResponse(companyId, sale, businessToday());
  }

  @Transactional
  public SaleResponse recordSalePayment(
      UUID companyId, UUID saleId, SalePaymentRequest request, UUID actorId) {
    SaleModel sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));

    if (sale.getStatus() == SaleStatus.DRAFT
        || sale.getStatus() == SaleStatus.CANCELLED
        || sale.getStatus() == SaleStatus.PAID
        || sale.getStatus() == SaleStatus.REFUNDED) {
      throw new BusinessRuleException(
          "Cannot record payment for sale in status " + sale.getStatus() + ".");
    }

    List<AccountReceivableModel> receivables =
        receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId);
    if (receivables.isEmpty()) {
      throw new BusinessRuleException("Sale has no receivables to apply payment.");
    }

    BigDecimal paymentAmount = scaleMoney(request.amount());
    List<AccountReceivableModel> targetReceivables = new ArrayList<>();

    if (request.receivableId() != null) {
      AccountReceivableModel target =
          receivableRepository
              .findByIdAndCompanyIdForUpdate(request.receivableId(), companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Receivable not found with ID: " + request.receivableId()));
      if (!target.getSale().getId().equals(saleId)) {
        throw new BusinessRuleException("Receivable does not belong to sale " + saleId + ".");
      }
      validateReceivableCanAcceptPayment(target);
      if (paymentAmount.compareTo(target.getOutstandingAmount()) > 0) {
        throw new BusinessRuleException(
            "Payment amount ("
                + paymentAmount
                + ") exceeds receivable outstanding balance ("
                + target.getOutstandingAmount()
                + ").");
      }
      targetReceivables.add(target);
    } else {
      for (AccountReceivableModel rec : receivables) {
        AccountReceivableModel locked =
            receivableRepository
                .findByIdAndCompanyIdForUpdate(rec.getId(), companyId)
                .orElseThrow(
                    () ->
                        new ResourceNotFoundException(
                            "Receivable not found with ID: " + rec.getId()));
        if (locked.getStatus() == ReceivableStatus.OPEN
            || locked.getStatus() == ReceivableStatus.PARTIALLY_PAID) {
          targetReceivables.add(locked);
        }
      }
      BigDecimal totalOutstanding =
          targetReceivables.stream()
              .map(AccountReceivableModel::getOutstandingAmount)
              .reduce(ZERO_MONEY, BigDecimal::add);
      if (targetReceivables.isEmpty() || totalOutstanding.compareTo(ZERO_MONEY) <= 0) {
        throw new BusinessRuleException("No open receivables remain on this sale.");
      }
      if (paymentAmount.compareTo(totalOutstanding) > 0) {
        throw new BusinessRuleException(
            "Payment amount ("
                + paymentAmount
                + ") exceeds total sale outstanding balance ("
                + totalOutstanding
                + ").");
      }
    }

    LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : businessToday();
    PaymentModel payment = new PaymentModel();
    payment.setCompanyId(companyId);
    payment.setDirection(PaymentDirection.RECEIPT);
    payment.setAmount(paymentAmount);
    payment.setPaymentDate(paymentDate);
    payment.setMethod(request.method());
    payment.setReference(normalizeOptional(request.reference()));
    payment.setRefund(false);
    payment.setStatus(PaymentStatus.POSTED);
    payment.setCreatedBy(actorId);
    PaymentModel savedPayment = paymentRepository.save(payment);

    BigDecimal remainingToAllocate = paymentAmount;
    for (AccountReceivableModel receivable : targetReceivables) {
      if (remainingToAllocate.compareTo(ZERO_MONEY) <= 0) {
        break;
      }
      BigDecimal outstanding = receivable.getOutstandingAmount();
      BigDecimal allocationAmount = remainingToAllocate.min(outstanding);
      if (allocationAmount.compareTo(ZERO_MONEY) <= 0) {
        continue;
      }

      PaymentAllocationModel allocation = new PaymentAllocationModel();
      allocation.setCompanyId(companyId);
      allocation.setPayment(savedPayment);
      allocation.setReceivable(receivable);
      allocation.setAmount(allocationAmount);
      allocationRepository.save(allocation);

      BigDecimal newAllocated = receivable.getAllocatedAmount().add(allocationAmount);
      BigDecimal newOutstanding = receivable.getOutstandingAmount().subtract(allocationAmount);
      receivable.setAllocatedAmount(newAllocated);
      receivable.setOutstandingAmount(newOutstanding);
      receivable.setStatus(
          newOutstanding.compareTo(ZERO_MONEY) == 0
              ? ReceivableStatus.PAID
              : ReceivableStatus.PARTIALLY_PAID);
      receivable.setUpdatedBy(actorId);
      receivableRepository.save(receivable);

      remainingToAllocate = remainingToAllocate.subtract(allocationAmount);
    }

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PAYMENT_POSTED,
        "PAYMENT",
        savedPayment.getId());
    recalculateSaleStatus(companyId, sale, actorId);

    return toSaleResponse(companyId, sale, businessToday());
  }

  @Transactional
  public AccountReceivableResponse recordReceivablePayment(
      UUID companyId, UUID receivableId, SalePaymentRequest request, UUID actorId) {
    AccountReceivableModel receivable =
        receivableRepository
            .findWithSaleAndCustomerByIdAndCompanyId(receivableId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException("Receivable not found with ID: " + receivableId));

    SalePaymentRequest targetedRequest =
        new SalePaymentRequest(
            receivableId,
            request.amount(),
            request.paymentDate(),
            request.method(),
            request.reference());
    recordSalePayment(companyId, receivable.getSale().getId(), targetedRequest, actorId);
    return getReceivableById(companyId, receivableId);
  }

  @Transactional
  public AccountReceivableResponse cancelReceivable(
      UUID companyId, UUID receivableId, ReasonRequest request, UUID actorId) {
    UUID saleId =
        receivableRepository
            .findWithSaleAndCustomerByIdAndCompanyId(receivableId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException("Receivable not found with ID: " + receivableId))
            .getSale()
            .getId();
    SaleModel sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));
    AccountReceivableModel receivable =
        receivableRepository
            .findByIdAndCompanyIdForUpdate(receivableId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException("Receivable not found with ID: " + receivableId));

    if (receivable.getStatus() == ReceivableStatus.PAID
        || receivable.getStatus() == ReceivableStatus.CANCELLED
        || receivable.getStatus() == ReceivableStatus.WRITTEN_OFF) {
      throw new BusinessRuleException(
          "Invalid receivable state transition: cannot cancel receivable in status "
              + receivable.getStatus()
              + ".");
    }
    if (receivable.getAllocatedAmount().compareTo(ZERO_MONEY) > 0) {
      throw new BusinessRuleException(
          "Invalid receivable state transition: cannot cancel a receivable that already has allocated payments. Use write-off for remaining uncollectible balance.");
    }

    String reason = request.reason().trim();
    Instant now = Instant.now();
    receivable.setStatus(ReceivableStatus.CANCELLED);
    receivable.setOutstandingAmount(ZERO_MONEY);
    receivable.setCancellationReason(reason);
    receivable.setCancelledAt(now);
    receivable.setCancelledBy(actorId);
    receivable.setUpdatedBy(actorId);
    receivableRepository.save(receivable);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.RECEIVABLE_CANCELLED,
        "RECEIVABLE",
        receivableId);
    recalculateSaleStatus(companyId, sale, actorId);

    return getReceivableById(companyId, receivableId);
  }

  @Transactional
  public AccountReceivableResponse writeOffReceivable(
      UUID companyId, UUID receivableId, ReasonRequest request, UUID actorId) {
    UUID saleId =
        receivableRepository
            .findWithSaleAndCustomerByIdAndCompanyId(receivableId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException("Receivable not found with ID: " + receivableId))
            .getSale()
            .getId();
    SaleModel sale =
        saleRepository
            .findByIdAndCompanyIdForUpdate(saleId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));
    AccountReceivableModel receivable =
        receivableRepository
            .findByIdAndCompanyIdForUpdate(receivableId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException("Receivable not found with ID: " + receivableId));

    if (receivable.getStatus() != ReceivableStatus.OPEN
        && receivable.getStatus() != ReceivableStatus.PARTIALLY_PAID) {
      throw new BusinessRuleException(
          "Invalid receivable state transition: cannot write off receivable in status "
              + receivable.getStatus()
              + ".");
    }
    if (receivable.getOutstandingAmount().compareTo(ZERO_MONEY) <= 0) {
      throw new BusinessRuleException("Receivable has no outstanding balance to write off.");
    }

    String reason = request.reason().trim();
    BigDecimal writtenOffAmount = receivable.getOutstandingAmount();

    WriteOffModel writeOff = new WriteOffModel();
    writeOff.setCompanyId(companyId);
    writeOff.setReceivable(receivable);
    writeOff.setAmount(writtenOffAmount);
    writeOff.setWriteOff(true);
    writeOff.setWrittenOffAt(businessToday());
    writeOff.setReason(reason);
    writeOff.setActorId(actorId);
    writeOffRepository.save(writeOff);

    receivable.setOutstandingAmount(ZERO_MONEY);
    receivable.setStatus(ReceivableStatus.WRITTEN_OFF);
    receivable.setUpdatedBy(actorId);
    receivableRepository.save(receivable);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.RECEIVABLE_WRITTEN_OFF,
        "RECEIVABLE",
        receivableId);
    recalculateSaleStatus(companyId, sale, actorId);

    return getReceivableById(companyId, receivableId);
  }

  private void validateReceivableCanAcceptPayment(AccountReceivableModel receivable) {
    if (receivable.getStatus() != ReceivableStatus.OPEN
        && receivable.getStatus() != ReceivableStatus.PARTIALLY_PAID) {
      throw new BusinessRuleException(
          "Invalid receivable state transition: cannot apply payment to receivable in status "
              + receivable.getStatus()
              + ".");
    }
    if (receivable.getOutstandingAmount().compareTo(ZERO_MONEY) <= 0) {
      throw new BusinessRuleException("Receivable has no remaining balance to pay.");
    }
  }

  private void recalculateSaleStatus(UUID companyId, SaleModel sale, UUID actorId) {
    if (sale.getStatus() == SaleStatus.DRAFT
        || sale.getStatus() == SaleStatus.CANCELLED
        || sale.getStatus() == SaleStatus.REFUNDED) {
      return;
    }

    List<AccountReceivableModel> receivables =
        receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId());
    if (receivables.isEmpty()) {
      return;
    }

    boolean allCancelled =
        receivables.stream().allMatch(r -> r.getStatus() == ReceivableStatus.CANCELLED);
    if (allCancelled) {
      sale.setStatus(SaleStatus.CANCELLED);
      if (sale.getCancellationReason() == null) {
        sale.setCancellationReason("All receivables cancelled");
      }
      if (sale.getCancelledAt() == null) {
        sale.setCancelledAt(Instant.now());
        sale.setCancelledBy(actorId);
      }
      sale.setUpdatedBy(actorId);
      saleRepository.save(sale);
      return;
    }

    BigDecimal totalOutstanding =
        receivables.stream()
            .map(AccountReceivableModel::getOutstandingAmount)
            .reduce(ZERO_MONEY, BigDecimal::add);
    BigDecimal totalAllocated =
        receivables.stream()
            .map(AccountReceivableModel::getAllocatedAmount)
            .reduce(ZERO_MONEY, BigDecimal::add);

    if (totalOutstanding.compareTo(ZERO_MONEY) == 0) {
      if (totalAllocated.compareTo(sale.getTotalAmount()) == 0) {
        sale.setStatus(SaleStatus.PAID);
      } else if (totalAllocated.compareTo(ZERO_MONEY) > 0) {
        sale.setStatus(SaleStatus.PARTIALLY_PAID);
      } else {
        sale.setStatus(SaleStatus.PENDING);
      }
    } else if (totalAllocated.compareTo(ZERO_MONEY) > 0) {
      sale.setStatus(SaleStatus.PARTIALLY_PAID);
    } else {
      sale.setStatus(SaleStatus.PENDING);
    }
    sale.setUpdatedBy(actorId);
    saleRepository.save(sale);
  }

  private CustomerModel findActiveCustomer(UUID companyId, UUID customerId) {
    CustomerModel customer =
        customerRepository
            .findByIdAndCompanyId(customerId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Customer not found with ID: " + customerId));
    if (!customer.isActive()) {
      throw new BusinessRuleException("Cannot create sale for an inactive customer.");
    }
    return customer;
  }

  private List<PreparedSaleItem> prepareItems(UUID companyId, List<SaleItemRequest> itemRequests) {
    if (itemRequests == null || itemRequests.isEmpty()) {
      throw new BusinessRuleException("Sale must contain at least one item.");
    }
    List<PreparedSaleItem> prepared = new ArrayList<>();
    Map<UUID, BigDecimal> productTotalsInRequest = new HashMap<>();

    for (SaleItemRequest itemReq : itemRequests) {
      ProductModel product =
          productRepository
              .findByIdAndCompanyId(itemReq.productId(), companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Product not found with ID: " + itemReq.productId()));
      if (!product.isActive()) {
        throw new BusinessRuleException(
            "Cannot include inactive item in sale: " + product.getName());
      }

      BigDecimal quantity = itemReq.quantity().setScale(4, RoundingMode.HALF_UP);
      if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
        throw new BusinessRuleException("Item quantity must be greater than zero.");
      }

      BigDecimal unitPrice = itemReq.unitPrice() != null ? itemReq.unitPrice() : product.getPrice();
      if (unitPrice == null) {
        throw new BusinessRuleException(
            "Unit price is required for item '" + product.getName() + "'.");
      }
      unitPrice = unitPrice.setScale(4, RoundingMode.HALF_UP);
      if (unitPrice.compareTo(BigDecimal.ZERO) < 0) {
        throw new BusinessRuleException("Unit price must not be negative.");
      }

      BigDecimal grossAmount = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
      BigDecimal discount = scaleMoney(itemReq.discount());
      if (discount.compareTo(grossAmount) > 0) {
        throw new BusinessRuleException(
            "Item discount ("
                + discount
                + ") cannot exceed item gross amount ("
                + grossAmount
                + ").");
      }
      BigDecimal netAmount = grossAmount.subtract(discount);

      BigDecimal cumulativeQty =
          productTotalsInRequest.merge(product.getId(), quantity, BigDecimal::add);
      BigDecimal available =
          product.getQuantityOnHand() == null ? BigDecimal.ZERO : product.getQuantityOnHand();
      if (available.compareTo(cumulativeQty) < 0) {
        throw new BusinessRuleException(
            "Insufficient stock for product '"
                + product.getName()
                + "': available "
                + available.toPlainString()
                + ", requested "
                + cumulativeQty.toPlainString()
                + ".");
      }

      prepared.add(
          new PreparedSaleItem(product, quantity, unitPrice, grossAmount, discount, netAmount));
    }

    return prepared;
  }

  private List<PreparedInstallment> prepareInstallmentSchedule(
      SaleRequest request, LocalDate saleDate, BigDecimal totalAmount) {
    List<InstallmentRequest> customInstallments = request.installments();
    if (customInstallments != null && !customInstallments.isEmpty()) {
      int count = customInstallments.size();
      if (request.installmentCount() != null && request.installmentCount() != count) {
        throw new BusinessRuleException(
            "Installment count ("
                + request.installmentCount()
                + ") does not match provided installments ("
                + count
                + ").");
      }

      boolean allAmountsProvided = customInstallments.stream().allMatch(i -> i.amount() != null);
      boolean noAmountsProvided = customInstallments.stream().allMatch(i -> i.amount() == null);
      if (!allAmountsProvided && !noAmountsProvided) {
        throw new BusinessRuleException(
            "Custom installments must either specify amounts for all installments or omit amounts to split evenly.");
      }

      List<BigDecimal> splitAmounts =
          noAmountsProvided
              ? splitAmountEvenly(totalAmount, count)
              : customInstallments.stream().map(i -> scaleMoney(i.amount())).toList();

      BigDecimal sum = splitAmounts.stream().reduce(ZERO_MONEY, BigDecimal::add);
      if (sum.compareTo(totalAmount) != 0) {
        throw new BusinessRuleException(
            "Sum of installment amounts ("
                + sum
                + ") must equal calculated sale total ("
                + totalAmount
                + ").");
      }

      List<PreparedInstallment> result = new ArrayList<>();
      for (int i = 0; i < count; i++) {
        LocalDate dueDate = customInstallments.get(i).dueDate();
        if (dueDate.isBefore(saleDate)) {
          throw new BusinessRuleException(
              "Installment due date ("
                  + dueDate
                  + ") cannot be earlier than sale date ("
                  + saleDate
                  + ").");
        }
        BigDecimal amount = splitAmounts.get(i);
        if (amount.compareTo(ZERO_MONEY) <= 0) {
          throw new BusinessRuleException("Each installment amount must be greater than zero.");
        }
        result.add(new PreparedInstallment(i + 1, count, dueDate, amount));
      }
      return result;
    }

    int count = request.installmentCount() != null ? request.installmentCount() : 1;
    if (count < 1) {
      throw new BusinessRuleException("Installment count must be at least 1.");
    }
    LocalDate firstDueDate = request.firstDueDate() != null ? request.firstDueDate() : saleDate;
    if (firstDueDate.isBefore(saleDate)) {
      throw new BusinessRuleException(
          "First due date ("
              + firstDueDate
              + ") cannot be earlier than sale date ("
              + saleDate
              + ").");
    }
    int intervalDays =
        request.installmentIntervalDays() != null ? request.installmentIntervalDays() : 30;
    if (intervalDays < 1) {
      throw new BusinessRuleException("Installment interval days must be at least 1.");
    }

    List<BigDecimal> amounts = splitAmountEvenly(totalAmount, count);
    List<PreparedInstallment> schedule = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      LocalDate dueDate = firstDueDate.plusDays((long) i * intervalDays);
      schedule.add(new PreparedInstallment(i + 1, count, dueDate, amounts.get(i)));
    }
    return schedule;
  }

  private List<BigDecimal> splitAmountEvenly(BigDecimal totalAmount, int count) {
    BigDecimal countDecimal = BigDecimal.valueOf(count);
    BigDecimal baseInstallment = totalAmount.divide(countDecimal, 2, RoundingMode.DOWN);
    if (baseInstallment.compareTo(ZERO_MONEY) <= 0) {
      throw new BusinessRuleException(
          "Sale total ("
              + totalAmount
              + ") is too small to split into "
              + count
              + " positive installments.");
    }
    BigDecimal remainder =
        totalAmount.subtract(baseInstallment.multiply(BigDecimal.valueOf(count - 1)));
    List<BigDecimal> amounts = new ArrayList<>(count);
    for (int i = 0; i < count - 1; i++) {
      amounts.add(baseInstallment);
    }
    amounts.add(remainder);
    return amounts;
  }

  private SaleResponse toSaleResponse(UUID companyId, SaleModel sale, LocalDate today) {
    List<SaleItemModel> items =
        saleItemRepository.findByCompanyIdAndSaleIdOrderByCreatedAtAsc(companyId, sale.getId());
    List<SaleInstallmentScheduleModel> schedules =
        scheduleRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId());
    List<AccountReceivableModel> receivables =
        receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId());

    Map<UUID, List<PaymentAllocationModel>> allocationsByReceivable =
        receivables.isEmpty()
            ? Map.of()
            : allocationRepository
                .findByCompanyIdAndReceivableSaleIdOrderByCreatedAtDesc(companyId, sale.getId())
                .stream()
                .collect(Collectors.groupingBy(a -> a.getReceivable().getId()));
    Map<UUID, WriteOffModel> writeOffByReceivable =
        receivables.isEmpty()
            ? Map.of()
            : writeOffRepository
                .findByCompanyIdAndReceivableSaleId(companyId, sale.getId())
                .stream()
                .collect(Collectors.toMap(w -> w.getReceivable().getId(), w -> w));

    List<AccountReceivableResponse> receivableResponses =
        receivables.stream()
            .map(
                rec ->
                    toReceivableResponse(
                        rec,
                        allocationsByReceivable.getOrDefault(rec.getId(), List.of()),
                        writeOffByReceivable.get(rec.getId()),
                        today))
            .toList();

    BigDecimal allocatedAmount =
        receivables.stream()
            .map(AccountReceivableModel::getAllocatedAmount)
            .reduce(ZERO_MONEY, BigDecimal::add);
    BigDecimal outstandingAmount =
        receivables.isEmpty()
            ? (sale.getStatus() == SaleStatus.CANCELLED ? ZERO_MONEY : sale.getTotalAmount())
            : receivables.stream()
                .map(AccountReceivableModel::getOutstandingAmount)
                .reduce(ZERO_MONEY, BigDecimal::add);

    SaleStatus effectiveStatus = deriveSaleStatus(sale, receivableResponses);

    return new SaleResponse(
        sale.getId(),
        sale.getCustomer().getId(),
        sale.getCustomer().getColaborador(),
        sale.getCustomer().getCpf(),
        sale.getCustomer().getNumeroContato(),
        sale.getSaleDate(),
        sale.getStatus(),
        effectiveStatus,
        decimalMoney(sale.getSubtotalAmount()),
        decimalMoney(sale.getItemDiscountTotal()),
        decimalMoney(sale.getSaleDiscount()),
        decimalMoney(sale.getAdditionalCharges()),
        decimalMoney(sale.getTotalAmount()),
        decimalMoney(allocatedAmount),
        decimalMoney(outstandingAmount),
        sale.getNotes(),
        sale.getCancellationReason(),
        sale.getCancelledAt(),
        sale.getCancelledBy(),
        items.stream().map(this::toItemResponse).toList(),
        schedules.stream().map(this::toScheduleResponse).toList(),
        receivableResponses,
        sale.getCreatedAt(),
        sale.getUpdatedAt());
  }

  private SaleStatus deriveSaleStatus(SaleModel sale, List<AccountReceivableResponse> receivables) {
    SaleStatus persisted = sale.getStatus();
    if (persisted == SaleStatus.PENDING || persisted == SaleStatus.PARTIALLY_PAID) {
      boolean hasOverdueReceivable =
          receivables.stream().anyMatch(AccountReceivableResponse::overdue);
      if (hasOverdueReceivable) {
        return SaleStatus.OVERDUE;
      }
    }
    return persisted;
  }

  private AccountReceivableResponse toReceivableResponse(
      AccountReceivableModel receivable,
      List<PaymentAllocationModel> allocations,
      WriteOffModel writeOff,
      LocalDate today) {
    boolean isOverdue =
        (receivable.getStatus() == ReceivableStatus.OPEN
                || receivable.getStatus() == ReceivableStatus.PARTIALLY_PAID)
            && receivable.getOutstandingAmount().compareTo(ZERO_MONEY) > 0
            && receivable.getDueDate().isBefore(today);

    ReceivableStatus effectiveStatus =
        isOverdue ? ReceivableStatus.OVERDUE : receivable.getStatus();

    WriteOffResponse writeOffResponse =
        writeOff == null
            ? null
            : new WriteOffResponse(
                writeOff.getId(),
                receivable.getId(),
                decimalMoney(writeOff.getAmount()),
                writeOff.isWriteOff(),
                writeOff.getWrittenOffAt(),
                writeOff.getReason(),
                writeOff.getActorId(),
                writeOff.getCreatedAt());

    List<PaymentAllocationResponse> history =
        allocations.stream()
            .map(
                alloc ->
                    new PaymentAllocationResponse(
                        alloc.getId(),
                        alloc.getPayment().getId(),
                        receivable.getId(),
                        decimalMoney(alloc.getAmount()),
                        alloc.getPayment().getPaymentDate(),
                        alloc.getPayment().getMethod(),
                        alloc.getPayment().getReference(),
                        alloc.getPayment().getStatus(),
                        alloc.getCreatedAt()))
            .toList();

    return new AccountReceivableResponse(
        receivable.getId(),
        receivable.getSale().getId(),
        receivable.getCustomer().getId(),
        receivable.getCustomer().getColaborador(),
        receivable.getCustomer().getCpf(),
        receivable.getCustomer().getNumeroContato(),
        receivable.getInstallmentNumber(),
        receivable.getInstallmentCount(),
        decimalMoney(receivable.getOriginalAmount()),
        decimalMoney(receivable.getAllocatedAmount()),
        decimalMoney(receivable.getOutstandingAmount()),
        receivable.getDueDate(),
        receivable.getStatus(),
        effectiveStatus,
        isOverdue,
        receivable.getCancellationReason(),
        receivable.getCancelledAt(),
        receivable.getCancelledBy(),
        writeOffResponse,
        history,
        receivable.getCreatedAt(),
        receivable.getUpdatedAt());
  }

  private SaleItemResponse toItemResponse(SaleItemModel item) {
    return new SaleItemResponse(
        item.getId(),
        item.getProduct().getId(),
        item.getKind(),
        item.getCode(),
        item.getDescription(),
        item.getUnit(),
        decimalFour(item.getQuantity()),
        decimalFour(item.getUnitPrice()),
        decimalMoney(item.getGrossAmount()),
        decimalMoney(item.getDiscount()),
        decimalMoney(item.getNetAmount()),
        item.getCreatedAt());
  }

  private InstallmentScheduleResponse toScheduleResponse(SaleInstallmentScheduleModel schedule) {
    return new InstallmentScheduleResponse(
        schedule.getId(),
        schedule.getInstallmentNumber(),
        schedule.getInstallmentCount(),
        schedule.getDueDate(),
        decimalMoney(schedule.getAmount()));
  }

  private LocalDate businessToday() {
    return LocalDate.now(BUSINESS_ZONE);
  }

  private BigDecimal scaleMoney(BigDecimal value) {
    if (value == null) {
      return ZERO_MONEY;
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  private String decimalMoney(BigDecimal value) {
    return value == null ? null : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private String decimalFour(BigDecimal value) {
    return value == null ? null : value.setScale(4, RoundingMode.HALF_UP).toPlainString();
  }

  private String normalizeOptional(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private record PreparedSaleItem(
      ProductModel product,
      BigDecimal quantity,
      BigDecimal unitPrice,
      BigDecimal grossAmount,
      BigDecimal discount,
      BigDecimal netAmount) {}

  private record PreparedInstallment(
      int installmentNumber, int installmentCount, LocalDate dueDate, BigDecimal amount) {}
}
