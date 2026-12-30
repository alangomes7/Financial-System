package br.com.financial.reservation.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.service.InstallmentCalculationService;
import br.com.financial.installment.service.InstallmentCalculationService.CustomInstallmentSpec;
import br.com.financial.installment.service.InstallmentCalculationService.GeneratedInstallment;
import br.com.financial.installment.service.InstallmentCalculationService.ScheduleCalculationSummary;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.dto.PaymentAllocationItemResponse;
import br.com.financial.payment.entity.PaymentAllocation;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.repository.InstallmentBalanceAdjustmentRepository;
import br.com.financial.payment.repository.PaymentAllocationRepository;
import br.com.financial.payment.service.PaymentAllocationService;
import br.com.financial.payment.service.PaymentSequenceCalculator;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.dto.AddReservationInstallmentRequest;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationInstallmentInputRequest;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.ReservationSummaryResponse;
import br.com.financial.reservation.dto.UpdateReservationInstallmentScheduleRequest;
import br.com.financial.reservation.dto.UpdateReservationItemPriceRequest;
import br.com.financial.reservation.dto.UpdateReservationPaymentRequest;
import br.com.financial.reservation.dto.UpdateReservationNameRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.dto.UpdateReservationStatusRequest;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationItem;
import br.com.financial.reservation.entity.ReservationOrigin;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.entity.ReservationStatusHistory;
import br.com.financial.reservation.mapper.ReservationMapper;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationItemRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.reservation.repository.ReservationStatusHistoryRepository;
import br.com.financial.reservation.service.ReservationCalculationService.ReservationFinancialSummary;
import br.com.financial.security.AuthenticatedPrincipal;
import br.com.financial.security.PasswordConfirmationService;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ReservationService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
  private static final List<ReservationStatus> RESERVATION_STAGE_STATUSES =
      List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED);
  private static final List<ReservationStatus> SALLE_STAGE_STATUSES =
      List.of(ReservationStatus.SALLE);

  private final ReservationRepository reservationRepository;
  private final ReservationItemRepository reservationItemRepository;
  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationPaymentRepository reservationPaymentRepository;
  private final ReservationStatusHistoryRepository reservationStatusHistoryRepository;
  private final CompanyRepository companyRepository;
  private final CustomerRepository customerRepository;
  private final ProductRepository productRepository;
  private final InventoryService inventoryService;
  private final StockMovementRepository stockMovementRepository;
  private final InstallmentCalculationService installmentCalculationService;
  private final ReservationCalculationService calculationService;
  private final ReservationMapper reservationMapper;
  private final PaymentAllocationService paymentAllocationService;
  private final PaymentAllocationRepository paymentAllocationRepository;
  private final InstallmentBalanceAdjustmentRepository balanceAdjustmentRepository;
  private final TenantAccessGuard tenantAccessGuard;
  private final PasswordConfirmationService passwordConfirmationService;
  private final Clock clock;

  @Transactional
  public ReservationResponse createReservation(CreateReservationRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    companyRepository
        .findByIdForUpdate(companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Company not found"));

    String clientRequestId = trimToNull(request.clientRequestId());
    if (clientRequestId != null) {
      java.util.Optional<Reservation> existing =
          reservationRepository.findByCompanyIdAndClientRequestId(companyId, clientRequestId);
      if (existing.isPresent()) {
        return loadEnrichedResponse(companyId, existing.get());
      }
    }

    Customer customer =
        customerRepository
            .findByIdAndCompanyIdAndDeletedAtIsNull(request.customerId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    Set<UUID> requestedProductIds =
        request.items().stream()
            .map(CreateReservationItemRequest::productId)
            .collect(Collectors.toSet());
    List<Product> products =
        productRepository.findAllByIdInAndCompanyIdAndDeletedAtIsNull(
            requestedProductIds, companyId);
    Map<UUID, Product> productsById =
        products.stream().collect(Collectors.toMap(Product::getId, Function.identity()));

    if (productsById.size() != requestedProductIds.size()) {
      throw new ResourceNotFoundException("Product not found");
    }

    List<BigDecimal> resolvedRefUnitPrices = new ArrayList<>(request.items().size());
    for (CreateReservationItemRequest itemReq : request.items()) {
      Product product = productsById.get(itemReq.productId());
      BigDecimal refUnit =
          itemReq.unitPrice() != null
              ? itemReq.unitPrice().setScale(2, RoundingMode.HALF_UP)
              : product.getPrice().setScale(2, RoundingMode.HALF_UP);
      resolvedRefUnitPrices.add(refUnit);
    }

    boolean anyExplicitFinalPrice =
        request.items().stream().anyMatch(i -> i.finalUnitPrice() != null);
    List<BigDecimal> resolvedFinalUnitPrices = new ArrayList<>(request.items().size());
    BigDecimal agreedTotal;
    if (anyExplicitFinalPrice) {
      BigDecimal itemsFinalSum = ZERO;
      for (int i = 0; i < request.items().size(); i++) {
        CreateReservationItemRequest itemReq = request.items().get(i);
        BigDecimal finalUnit =
            itemReq.finalUnitPrice() != null
                ? itemReq.finalUnitPrice().setScale(2, RoundingMode.HALF_UP)
                : resolvedRefUnitPrices.get(i);
        if (finalUnit.compareTo(ZERO) < 0) {
          throw new BadRequestException("Final unit price cannot be negative");
        }
        resolvedFinalUnitPrices.add(finalUnit);
        itemsFinalSum =
            itemsFinalSum.add(
                finalUnit
                    .multiply(BigDecimal.valueOf(itemReq.quantity()))
                    .setScale(2, RoundingMode.HALF_UP));
      }
      itemsFinalSum = itemsFinalSum.setScale(2, RoundingMode.HALF_UP);
      if (request.totalAmount() != null) {
        BigDecimal reqTotal = request.totalAmount().setScale(2, RoundingMode.HALF_UP);
        if (reqTotal.compareTo(itemsFinalSum) != 0) {
          throw new BadRequestException(
              "Agreed total amount ("
                  + reqTotal
                  + ") must equal the sum of item final prices ("
                  + itemsFinalSum
                  + ")");
        }
      }
      agreedTotal = itemsFinalSum;
    } else {
      if (request.totalAmount() == null) {
        throw new BadRequestException("Agreed total amount is required");
      }
      agreedTotal = request.totalAmount().setScale(2, RoundingMode.HALF_UP);
      if (agreedTotal.compareTo(ZERO) < 0) {
        throw new BadRequestException("Agreed total amount cannot be negative");
      }
      BigDecimal catalogSum = ZERO;
      List<ReservationItemResponse> syntheticItems = new ArrayList<>(request.items().size());
      for (int i = 0; i < request.items().size(); i++) {
        CreateReservationItemRequest itemReq = request.items().get(i);
        BigDecimal refUnit = resolvedRefUnitPrices.get(i);
        catalogSum =
            catalogSum.add(
                refUnit
                    .multiply(BigDecimal.valueOf(itemReq.quantity()))
                    .setScale(2, RoundingMode.HALF_UP));
        syntheticItems.add(
            new ReservationItemResponse(
                null, itemReq.productId(), "", itemReq.quantity(), refUnit));
      }
      if (catalogSum.compareTo(agreedTotal) == 0) {
        resolvedFinalUnitPrices.addAll(resolvedRefUnitPrices);
      } else {
        List<BigDecimal> allocatedLines =
            ReservationPdfService.resolveItemFinalPrices(syntheticItems, agreedTotal);
        for (int i = 0; i < request.items().size(); i++) {
          int qty = request.items().get(i).quantity();
          BigDecimal unitFinal =
              qty > 0
                  ? allocatedLines
                      .get(i)
                      .divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP)
                  : allocatedLines.get(i);
          resolvedFinalUnitPrices.add(unitFinal);
        }
      }
    }

    BigDecimal discountAmount =
        request.discountAmount() == null
            ? ZERO
            : request.discountAmount().setScale(2, RoundingMode.HALF_UP);
    if (discountAmount.compareTo(ZERO) < 0) {
      throw new BadRequestException("Discount amount cannot be negative");
    }

    BigDecimal downPayment = normalizeOptionalDownPayment(request.downPaymentAmount());
    if (downPayment.compareTo(agreedTotal) > 0) {
      throw new BadRequestException("Down payment amount cannot exceed total sale amount");
    }
    if (downPayment.compareTo(ZERO) > 0 && request.downPaymentMethod() == null) {
      throw new BadRequestException("Payment method is required for down payment");
    }

    BigDecimal remainingBalance =
        agreedTotal.subtract(downPayment).setScale(2, RoundingMode.HALF_UP);

    if (request.installmentCount() != null && request.installmentCount() < 1) {
      throw new BadRequestException("Installment count must be at least 1");
    }

    InstallmentConfigurationMode requestedMode =
        request.installmentConfigurationMode() != null
            ? request.installmentConfigurationMode()
            : (request.installments() != null && !request.installments().isEmpty()
                ? InstallmentConfigurationMode.CUSTOM
                : InstallmentConfigurationMode.EQUAL);

    List<GeneratedInstallment> prevalidatedInstallments;
    if (downPayment.compareTo(ZERO) > 0 && remainingBalance.compareTo(ZERO) == 0) {
      if (request.installments() != null && !request.installments().isEmpty()) {
        throw new BadRequestException(
            "Cannot configure installments when down payment covers the full sale amount");
      }
      prevalidatedInstallments = List.of();
    } else {
      prevalidatedInstallments =
          resolveInitialInstallments(
              remainingBalance, requestedMode, request, downPayment.compareTo(ZERO) > 0);
      if (!prevalidatedInstallments.isEmpty()) {
        BigDecimal installmentsSum =
            prevalidatedInstallments.stream()
                .map(GeneratedInstallment::amount)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        if (installmentsSum.compareTo(remainingBalance) != 0) {
          throw new IllegalStateException(
              "Generated installments total ("
                  + installmentsSum
                  + ") does not match remaining balance ("
                  + remainingBalance
                  + ")");
        }
        if (downPayment.add(installmentsSum).compareTo(agreedTotal) != 0) {
          throw new IllegalStateException(
              "Down payment plus installments must equal total sale amount");
        }
      }
    }

    ReservationStatus initialStatus =
        request.initialStatus() != null ? request.initialStatus() : ReservationStatus.PENDING;
    if (initialStatus != ReservationStatus.PENDING && initialStatus != ReservationStatus.SALLE) {
      throw new BadRequestException("Initial status must be PENDING or SALLE");
    }
    boolean directSalle = initialStatus == ReservationStatus.SALLE;
    Instant effectiveDate =
        request.reservationDate() != null ? request.reservationDate() : Instant.now(clock);

    int nextReservationNumber =
        reservationRepository.findMaxReservationNumberByCompanyId(companyId) + 1;

    Reservation reservation = new Reservation();
    reservation.setCompanyId(companyId);
    reservation.setReservationNumber(nextReservationNumber);
    reservation.setCustomerId(customer.getId());
    reservation.setReservationDate(effectiveDate);
    reservation.setExpectedDeliveryDate(request.expectedDeliveryDate());
    reservation.setTotalAmount(agreedTotal);
    reservation.setDiscountAmount(discountAmount);
    reservation.setPaymentDay(request.paymentDay());
    reservation.setInstallmentConfigurationMode(requestedMode);
    reservation.setClientRequestId(clientRequestId);
    reservation.setNotes(trimToNull(request.notes()));
    reservation.setOrigin(directSalle ? ReservationOrigin.SALLE : ReservationOrigin.RESERVATION);
    reservation.setStatus(initialStatus);
    if (directSalle) {
      reservation.setSalleAt(effectiveDate);
    }
    reservation.setStockAllocated(true);
    reservation = reservationRepository.saveAndFlush(reservation);

    List<ReservationItem> items = new ArrayList<>(request.items().size());
    for (int i = 0; i < request.items().size(); i++) {
      CreateReservationItemRequest itemReq = request.items().get(i);
      Product product = productsById.get(itemReq.productId());
      ReservationItem item = new ReservationItem();
      item.setCompanyId(companyId);
      item.setReservationId(reservation.getId());
      item.setProductId(product.getId());
      item.setProductName(product.getName());
      item.setQuantity(itemReq.quantity());
      item.setUnitPrice(resolvedRefUnitPrices.get(i));
      item.setFinalUnitPrice(resolvedFinalUnitPrices.get(i));
      items.add(item);
    }
    items = reservationItemRepository.saveAll(items);

    reservation.setSaleName(
        buildDefaultSaleName(
            customer.getName(),
            items.stream().map(ReservationItem::getProductName).toList(),
            reservation.getReservationDate()));
    reservation = reservationRepository.save(reservation);

    List<ReservationPayment> recordedPayments = List.of();
    if (downPayment.compareTo(ZERO) > 0) {
      ReservationPayment dp =
          buildDownPaymentEntity(
              companyId,
              reservation.getId(),
              downPayment,
              request.downPaymentMethod(),
              request.downPaymentDate() != null ? request.downPaymentDate() : effectiveDate,
              request.downPaymentTransactionReference(),
              request.downPaymentNotes());
      dp = reservationPaymentRepository.saveAndFlush(dp);
      recordedPayments = List.of(dp);
    }

    List<ReservationInstallment> installments = List.of();
    if (!prevalidatedInstallments.isEmpty()) {
      List<ReservationInstallment> installmentEntities =
          new ArrayList<>(prevalidatedInstallments.size());
      for (GeneratedInstallment gen : prevalidatedInstallments) {
        ReservationInstallment ri = new ReservationInstallment();
        ri.setCompanyId(companyId);
        ri.setReservationId(reservation.getId());
        ri.setInstallmentNumber(gen.installmentNumber());
        ri.setAmount(gen.amount());
        ri.setOriginalAmount(gen.amount());
        ri.setDueDate(gen.dueDate());
        ri.setManualAmount(gen.manualAmount());
        ri.setDescription(gen.description());
        installmentEntities.add(ri);
      }
      installments = reservationInstallmentRepository.saveAllAndFlush(installmentEntities);
    }

    inventoryService.allocateStockForReservation(
        companyId, reservation.getId(), aggregateQuantities(items));

    ReservationStatusHistory history =
        recordStatusChange(
            companyId,
            reservation.getId(),
            null,
            initialStatus,
            resolveCurrentActorEmail(),
            directSalle ? "Direct Salle created" : "Reservation created");

    ReservationFinancialSummary summary = summarizePayments(reservation, recordedPayments);
    return reservationMapper.toResponse(
        reservation,
        customer,
        items,
        installments,
        Map.of(),
        recordedPayments,
        summary,
        List.of(history));
  }

  @Transactional(readOnly = true)
  public List<ReservationResponse> listReservations(UUID customerId, ReservationStatus status) {
    return listReservations(customerId, status, null);
  }

  @Transactional(readOnly = true)
  public List<ReservationResponse> listReservations(
      UUID customerId, ReservationStatus status, String view) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<Reservation> reservations;
    if (status != null) {
      if (customerId != null) {
        reservations =
            reservationRepository
                .findAllByCompanyIdAndCustomerIdAndStatusOrderByReservationDateDescCreatedAtDesc(
                    companyId, customerId, status);
      } else {
        reservations =
            reservationRepository.findAllByCompanyIdAndStatusOrderByReservationDateDescCreatedAtDesc(
                companyId, status);
      }
    } else if ("salles".equalsIgnoreCase(view)) {
      if (customerId != null) {
        reservations =
            reservationRepository
                .findAllByCompanyIdAndCustomerIdAndStatusInOrderByReservationDateDescCreatedAtDesc(
                    companyId, customerId, SALLE_STAGE_STATUSES);
      } else {
        reservations =
            reservationRepository
                .findAllByCompanyIdAndStatusInOrderByReservationDateDescCreatedAtDesc(
                    companyId, SALLE_STAGE_STATUSES);
      }
    } else if ("reservations".equalsIgnoreCase(view)) {
      if (customerId != null) {
        reservations =
            reservationRepository
                .findAllByCompanyIdAndCustomerIdAndStatusInOrderByReservationDateDescCreatedAtDesc(
                    companyId, customerId, RESERVATION_STAGE_STATUSES);
      } else {
        reservations =
            reservationRepository
                .findAllByCompanyIdAndStatusInOrderByReservationDateDescCreatedAtDesc(
                    companyId, RESERVATION_STAGE_STATUSES);
      }
    } else if (customerId != null) {
      reservations =
          reservationRepository
              .findAllByCompanyIdAndCustomerIdOrderByReservationDateDescCreatedAtDesc(
                  companyId, customerId);
    } else {
      reservations =
          reservationRepository.findAllByCompanyIdOrderByReservationDateDescCreatedAtDesc(companyId);
    }

    if (reservations.isEmpty()) {
      return List.of();
    }

    List<UUID> reservationIds = reservations.stream().map(Reservation::getId).toList();
    Set<UUID> customerIds =
        reservations.stream().map(Reservation::getCustomerId).collect(Collectors.toSet());

    Map<UUID, Customer> customersById =
        customerRepository.findAllByIdInAndCompanyId(customerIds, companyId).stream()
            .collect(Collectors.toMap(Customer::getId, Function.identity()));
    Map<UUID, List<ReservationItem>> itemsByReservationId =
        reservationItemRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscIdAsc(
                companyId, reservationIds)
            .stream()
            .collect(Collectors.groupingBy(ReservationItem::getReservationId));
    Map<UUID, List<ReservationInstallment>> installmentsByReservationId =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                companyId, reservationIds)
            .stream()
            .collect(Collectors.groupingBy(ReservationInstallment::getReservationId));
    List<UUID> allInstallmentIds =
        installmentsByReservationId.values().stream()
            .flatMap(List::stream)
            .map(ReservationInstallment::getId)
            .toList();
    Map<UUID, BigDecimal> paidByInstallmentId =
        allInstallmentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, allInstallmentIds);
    Map<UUID, List<ReservationPayment>> paymentsByReservationId =
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdInOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservationIds)
            .stream()
            .collect(Collectors.groupingBy(ReservationPayment::getReservationId));

    List<UUID> allPaymentIds =
        paymentsByReservationId.values().stream()
            .flatMap(List::stream)
            .map(ReservationPayment::getId)
            .toList();
    Map<UUID, List<PaymentAllocation>> allocationsByPaymentId =
        allPaymentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository
                .findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(
                    companyId, allPaymentIds)
                .stream()
                .collect(Collectors.groupingBy(PaymentAllocation::getPaymentId));

    return reservations.stream()
        .map(
            reservation -> {
              List<ReservationItem> items =
                  itemsByReservationId.getOrDefault(reservation.getId(), List.of());
              List<ReservationInstallment> installments =
                  installmentsByReservationId.getOrDefault(reservation.getId(), List.of());
              List<ReservationPayment> payments =
                  paymentsByReservationId.getOrDefault(reservation.getId(), List.of());
              ReservationFinancialSummary summary = summarizePayments(reservation, payments);
              return reservationMapper.toResponse(
                  reservation,
                  customersById.get(reservation.getCustomerId()),
                  items,
                  installments,
                  paidByInstallmentId,
                  payments,
                  allocationsByPaymentId,
                  summary,
                  List.of());
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public ReservationResponse getReservation(UUID reservationId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional(readOnly = true)
  public ReservationSummaryResponse getSummary() {
    List<ReservationResponse> all = listReservations(null, null, null);
    long totalCount = all.size();
    long activeCount = 0;
    long pendingCount = 0;
    long confirmedCount = 0;
    long salleCount = 0;
    long cancelledCount = 0;
    BigDecimal totalAgreed = ZERO;
    BigDecimal totalReceived = ZERO;
    BigDecimal totalOutstanding = ZERO;

    for (ReservationResponse r : all) {
      switch (r.status()) {
        case PENDING -> pendingCount++;
        case CONFIRMED -> confirmedCount++;
        case SALLE -> salleCount++;
        case CANCELLED -> cancelledCount++;
      }
      if (r.status() != ReservationStatus.CANCELLED) {
        activeCount++;
        totalAgreed = totalAgreed.add(r.totalAmount());
        totalReceived = totalReceived.add(r.paidAmount());
        totalOutstanding = totalOutstanding.add(r.outstandingBalance());
      }
    }

    return new ReservationSummaryResponse(
        totalCount,
        activeCount,
        pendingCount,
        confirmedCount,
        salleCount,
        cancelledCount,
        totalAgreed.setScale(2, RoundingMode.HALF_UP),
        totalReceived.setScale(2, RoundingMode.HALF_UP),
        totalOutstanding.setScale(2, RoundingMode.HALF_UP));
  }

  @Transactional
  public ReservationResponse updateReservation(
      UUID reservationId, UpdateReservationRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException("Cancelled reservations cannot be edited");
    }

    BigDecimal confirmedPaid =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservationId)
            .setScale(2, RoundingMode.HALF_UP);

    List<ReservationItem> currentItems =
        reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
            companyId, reservationId);

    boolean totalChanged = false;
    if (request.items() != null && !request.items().isEmpty()) {
      Map<UUID, ReservationItem> itemsById =
          currentItems.stream()
              .collect(Collectors.toMap(ReservationItem::getId, Function.identity()));
      Map<UUID, BigDecimal> requestedPrices = new LinkedHashMap<>();
      for (UpdateReservationItemPriceRequest itemReq : request.items()) {
        if (!itemsById.containsKey(itemReq.id())) {
          throw new BadRequestException("Reservation item not found: " + itemReq.id());
        }
        if (requestedPrices.containsKey(itemReq.id())) {
          throw new BadRequestException("Duplicate reservation item ID: " + itemReq.id());
        }
        requestedPrices.put(
            itemReq.id(), itemReq.finalUnitPrice().setScale(2, RoundingMode.HALF_UP));
      }

      BigDecimal itemsFinalSum = ZERO;
      for (ReservationItem item : currentItems) {
        BigDecimal effectiveFinalUnit =
            requestedPrices.getOrDefault(
                item.getId(),
                item.getFinalUnitPrice() != null ? item.getFinalUnitPrice() : item.getUnitPrice());
        itemsFinalSum =
            itemsFinalSum.add(
                effectiveFinalUnit
                    .multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP));
      }
      itemsFinalSum = itemsFinalSum.setScale(2, RoundingMode.HALF_UP);

      if (itemsFinalSum.compareTo(new BigDecimal("0.01")) < 0) {
        throw new BadRequestException("Total amount must be greater than zero");
      }
      if (request.totalAmount() != null
          && request.totalAmount().setScale(2, RoundingMode.HALF_UP).compareTo(itemsFinalSum)
              != 0) {
        throw new BadRequestException(
            "Agreed total amount must equal the sum of item final prices");
      }
      if (itemsFinalSum.compareTo(confirmedPaid) < 0) {
        throw new ConflictException(
            "Agreed total amount cannot be lower than already confirmed payments ("
                + confirmedPaid
                + ")");
      }
      for (ReservationItem item : currentItems) {
        BigDecimal updatedPrice = requestedPrices.get(item.getId());
        if (updatedPrice != null) {
          item.setFinalUnitPrice(updatedPrice);
        }
      }
      reservationItemRepository.saveAllAndFlush(currentItems);
      if (itemsFinalSum.compareTo(reservation.getTotalAmount().setScale(2, RoundingMode.HALF_UP))
          != 0) {
        reservation.setTotalAmount(itemsFinalSum);
        totalChanged = true;
      }
    } else if (request.totalAmount() != null) {
      BigDecimal nextTotal = request.totalAmount().setScale(2, RoundingMode.HALF_UP);
      if (nextTotal.compareTo(confirmedPaid) < 0) {
        throw new ConflictException(
            "Agreed total amount cannot be lower than already confirmed payments ("
                + confirmedPaid
                + ")");
      }
      if (nextTotal.compareTo(reservation.getTotalAmount().setScale(2, RoundingMode.HALF_UP))
          != 0) {
        reservation.setTotalAmount(nextTotal);
        totalChanged = true;
        if (!currentItems.isEmpty()) {
          List<ReservationItemResponse> syntheticItems =
              currentItems.stream()
                  .map(
                      it ->
                          new ReservationItemResponse(
                              it.getId(),
                              it.getProductId(),
                              it.getProductName(),
                              it.getQuantity(),
                              it.getUnitPrice()))
                  .toList();
          List<BigDecimal> allocatedLines =
              ReservationPdfService.resolveItemFinalPrices(syntheticItems, nextTotal);
          for (int i = 0; i < currentItems.size(); i++) {
            ReservationItem it = currentItems.get(i);
            int qty = it.getQuantity() != null && it.getQuantity() > 0 ? it.getQuantity() : 0;
            BigDecimal unitFinal =
                qty > 0
                    ? allocatedLines
                        .get(i)
                        .divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP)
                    : allocatedLines.get(i);
            it.setFinalUnitPrice(unitFinal);
          }
          reservationItemRepository.saveAllAndFlush(currentItems);
        }
      }
    }

    boolean downPaymentAdded = false;
    if (request.downPaymentAmount() != null) {
      BigDecimal requestedDp = normalizeOptionalDownPayment(request.downPaymentAmount());
      if (requestedDp.compareTo(ZERO) > 0) {
        java.util.Optional<ReservationPayment> existingDpOpt =
            reservationPaymentRepository
                .findFirstByCompanyIdAndReservationIdAndDownPaymentTrueAndStatusOrderByCreatedAtAsc(
                    companyId, reservationId, PaymentStatus.CONFIRMED);
        if (existingDpOpt.isPresent()) {
          BigDecimal existingDpAmt =
              existingDpOpt.get().getAmount().setScale(2, RoundingMode.HALF_UP);
          if (existingDpAmt.compareTo(requestedDp) != 0) {
            throw new ConflictException(
                "Down payment is already recorded for this sale and cannot be duplicated or modified during edit");
          }
          // Idempotent edit with the same down payment amount: never create a duplicate record.
        } else {
          BigDecimal availableOutstanding =
              reservation
                  .getTotalAmount()
                  .setScale(2, RoundingMode.HALF_UP)
                  .subtract(confirmedPaid)
                  .setScale(2, RoundingMode.HALF_UP);
          if (requestedDp.compareTo(availableOutstanding) > 0) {
            throw new BadRequestException(
                "Down payment amount cannot exceed the remaining outstanding balance ("
                    + availableOutstanding
                    + ")");
          }
          if (request.downPaymentMethod() == null) {
            throw new BadRequestException("Payment method is required for down payment");
          }
          ReservationPayment dp =
              buildDownPaymentEntity(
                  companyId,
                  reservationId,
                  requestedDp,
                  request.downPaymentMethod(),
                  request.downPaymentDate() != null
                      ? request.downPaymentDate()
                      : Instant.now(clock),
                  request.downPaymentTransactionReference(),
                  request.downPaymentNotes());
          reservationPaymentRepository.saveAndFlush(dp);
          downPaymentAdded = true;
        }
      }
    }

    reservation.setExpectedDeliveryDate(request.expectedDeliveryDate());
    reservation.setNotes(trimToNull(request.notes()));
    if (!reservation.isCustomName()) {
      Customer customer =
          customerRepository
              .findByIdAndCompanyIdAndDeletedAtIsNull(reservation.getCustomerId(), companyId)
              .orElse(null);
      reservation.setSaleName(
          buildDefaultSaleName(
              customer != null ? customer.getName() : "",
              currentItems.stream().map(ReservationItem::getProductName).toList(),
              reservation.getReservationDate()));
    }
    reservation = reservationRepository.saveAndFlush(reservation);

    if (request.installmentSchedule() != null) {
      return applyInstallmentScheduleUpdate(companyId, reservation, request.installmentSchedule());
    }
    if (totalChanged || downPaymentAdded) {
      recalculateExistingInstallmentsOnTotalChange(
          companyId, reservation, reservation.getTotalAmount());
    }

    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional
  public ReservationResponse updateReservationName(
      UUID reservationId, UpdateReservationNameRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (request.customName()) {
      String trimmed = trimToNull(request.saleName());
      if (trimmed == null) {
        throw new BadRequestException("Sale name cannot be blank");
      }
      reservation.setCustomName(true);
      reservation.setSaleName(trimmed.length() > 180 ? trimmed.substring(0, 180) : trimmed);
    } else {
      Customer customer =
          customerRepository
              .findByIdAndCompanyIdAndDeletedAtIsNull(reservation.getCustomerId(), companyId)
              .orElse(null);
      List<ReservationItem> currentItems =
          reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
              companyId, reservationId);
      reservation.setCustomName(false);
      reservation.setSaleName(
          buildDefaultSaleName(
              customer != null ? customer.getName() : "",
              currentItems.stream().map(ReservationItem::getProductName).toList(),
              reservation.getReservationDate()));
    }

    reservation = reservationRepository.save(reservation);
    return loadEnrichedResponse(companyId, reservation);
  }

  public static String buildDefaultSaleName(
      String customerName, List<String> productNames, Instant saleDate) {
    String customer = customerName != null && !customerName.isBlank() ? customerName.trim() : "Cliente";
    List<String> distinctProducts =
        productNames == null
            ? List.of()
            : productNames.stream()
                .filter(s -> s != null)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    String productsPart = distinctProducts.isEmpty() ? "Produto" : String.join(", ", distinctProducts);
    Instant effectiveDate = saleDate != null ? saleDate : Instant.now();
    String datePart =
        DateTimeFormatter.ofPattern("dd-MM-yyyy")
            .withZone(ZoneId.of("America/Sao_Paulo"))
            .format(effectiveDate);

    String full = customer + " - " + productsPart + " - " + datePart;
    if (full.length() <= 180) {
      return full;
    }
    int maxProductsLen = Math.max(10, 180 - customer.length() - datePart.length() - 9);
    String truncatedProducts =
        productsPart.length() > maxProductsLen
            ? productsPart.substring(0, maxProductsLen - 3) + "..."
            : productsPart;
    String result = customer + " - " + truncatedProducts + " - " + datePart;
    return result.length() > 180 ? result.substring(0, 180) : result;
  }

  @Transactional
  public ReservationResponse updateStatus(
      UUID reservationId, UpdateReservationStatusRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    ReservationStatus fromStatus = reservation.getStatus();
    ReservationStatus targetStatus = request.status();

    if (fromStatus == targetStatus) {
      throw new ConflictException("Reservation is already in status " + targetStatus);
    }
    if (!fromStatus.canTransitionTo(targetStatus)) {
      throw new ConflictException(
          "Cannot transition reservation from " + fromStatus + " to " + targetStatus);
    }

    String actorEmail = resolveCurrentActorEmail();
    Instant now = Instant.now(clock);
    String reason = trimToNull(request.reason());

    if (targetStatus == ReservationStatus.CANCELLED) {
      if (StringUtils.hasText(request.password())) {
        AuthenticatedPrincipal actor =
            passwordConfirmationService.verifyCurrentUserPassword(request.password());
        actorEmail = actor.email();
      }
      if (reservationPaymentRepository.existsByCompanyIdAndReservationIdAndStatus(
          companyId, reservationId, PaymentStatus.CONFIRMED)) {
        throw new ConflictException(
            "Cannot cancel a reservation with confirmed payments; cancel or refund payments first");
      }
      if (reservation.isStockAllocated()) {
        List<ReservationItem> items =
            reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
                companyId, reservationId);
        inventoryService.releaseStockForReservation(
            companyId, reservationId, aggregateQuantities(items));
        reservation.setStockAllocated(false);
      }
      reservation.setCancelledAt(now);
    } else if (targetStatus == ReservationStatus.CONFIRMED) {
      reservation.setConfirmedAt(now);
    } else if (targetStatus == ReservationStatus.SALLE) {
      if (!reservation.isStockAllocated()) {
        List<ReservationItem> items =
            reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
                companyId, reservationId);
        inventoryService.allocateStockForReservation(
            companyId, reservationId, aggregateQuantities(items));
        reservation.setStockAllocated(true);
      }
      reservation.setSalleAt(now);
    }

    reservation.setStatus(targetStatus);
    reservation = reservationRepository.save(reservation);

    recordStatusChange(companyId, reservationId, fromStatus, targetStatus, actorEmail, reason);

    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional
  public ReservationResponse addInstallment(
      UUID reservationId, AddReservationInstallmentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException(
          "Cannot add installments to a cancelled reservation");
    }

    if (request.amount() == null || request.amount().compareTo(ZERO) <= 0) {
      throw new BadRequestException("Installment amount must be greater than zero");
    }

    BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
    int nextNumber =
        reservationInstallmentRepository.findMaxInstallmentNumberByCompanyIdAndReservationId(
                companyId, reservationId)
            + 1;

    ReservationInstallment installment = new ReservationInstallment();
    installment.setCompanyId(companyId);
    installment.setReservationId(reservationId);
    installment.setInstallmentNumber(nextNumber);
    installment.setAmount(amount);
    installment.setOriginalAmount(amount);
    installment.setDueDate(request.dueDate());
    installment.setDescription(trimDescription(request.description()));
    installment.setManualAmount(
        request.manualAmount() != null ? request.manualAmount() : Boolean.TRUE);
    reservationInstallmentRepository.saveAndFlush(installment);

    BigDecimal nextTotal = reservation.getTotalAmount().add(amount).setScale(2, RoundingMode.HALF_UP);
    reservation.setTotalAmount(nextTotal);
    reservation = reservationRepository.save(reservation);

    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional
  public ReservationResponse updateInstallmentSchedule(
      UUID reservationId, UpdateReservationInstallmentScheduleRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    // Always lock Reservation FIRST to prevent deadlocks and serialize concurrent payments and
    // schedule reconfigurations.
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus().isTerminal()) {
      throw new ConflictException(
          "Cannot modify installments of a cancelled reservation");
    }

    return applyInstallmentScheduleUpdate(companyId, reservation, request);
  }

  private ReservationResponse applyInstallmentScheduleUpdate(
      UUID companyId,
      Reservation reservation,
      UpdateReservationInstallmentScheduleRequest request) {
    UUID reservationId = reservation.getId();
    InstallmentConfigurationMode targetMode =
        request.mode() != null
            ? request.mode()
            : (request.installments() != null && !request.installments().isEmpty()
                ? InstallmentConfigurationMode.CUSTOM
                : InstallmentConfigurationMode.EQUAL);

    List<ReservationInstallment> existing =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservationId);
    Map<UUID, ReservationInstallment> existingById =
        existing.stream()
            .collect(Collectors.toMap(ReservationInstallment::getId, Function.identity()));
    List<UUID> existingIds = existing.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidByInstallmentId =
        existingIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, existingIds);

    BigDecimal existingConfirmedPayments =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservationId)
            .setScale(2, RoundingMode.HALF_UP);
    BigDecimal agreedTotal = reservation.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
    BigDecimal currentOutstandingBeforeNewDp =
        agreedTotal.subtract(existingConfirmedPayments).setScale(2, RoundingMode.HALF_UP);

    // Optional down payment recorded during remaining-balance reconfiguration
    BigDecimal newDownPayment = normalizeOptionalDownPayment(request.downPaymentAmount());
    if (newDownPayment.compareTo(ZERO) > 0) {
      if (reservationPaymentRepository
          .existsByCompanyIdAndReservationIdAndDownPaymentTrueAndStatus(
              companyId, reservationId, PaymentStatus.CONFIRMED)) {
        throw new ConflictException("A down payment is already recorded for this sale");
      }
      if (newDownPayment.compareTo(currentOutstandingBeforeNewDp) > 0) {
        throw new BadRequestException(
            "Down payment amount cannot exceed the remaining outstanding balance ("
                + currentOutstandingBeforeNewDp
                + ")");
      }
      if (request.downPaymentMethod() == null) {
        throw new BadRequestException("Payment method is required for down payment");
      }
      ReservationPayment dp =
          buildDownPaymentEntity(
              companyId,
              reservationId,
              newDownPayment,
              request.downPaymentMethod(),
              request.downPaymentDate() != null
                  ? request.downPaymentDate()
                  : Instant.now(clock),
              request.downPaymentTransactionReference(),
              request.downPaymentNotes());
      reservationPaymentRepository.saveAndFlush(dp);
    }

    BigDecimal totalRecordedPayments =
        existingConfirmedPayments.add(newDownPayment).setScale(2, RoundingMode.HALF_UP);
    BigDecimal totalOutstandingBalance =
        agreedTotal.subtract(totalRecordedPayments).setScale(2, RoundingMode.HALF_UP);

    if (totalOutstandingBalance.compareTo(ZERO) < 0) {
      throw new ConflictException(
          "Cannot reconfigure installments when recorded payments exceed total sale amount");
    }
    if (totalOutstandingBalance.compareTo(ZERO) == 0 && newDownPayment.compareTo(ZERO) == 0) {
      throw new ConflictException(
          "Cannot reconfigure installments when there is no outstanding balance remaining");
    }

    // Partition installments into fully paid (immutable), partially paid (paid amount preserved,
    // remaining balance redistributed), and unpaid (replaced by the new outstanding schedule).
    List<ReservationInstallment> fullyPaid = new ArrayList<>();
    List<ReservationInstallment> partiallyPaid = new ArrayList<>();
    List<ReservationInstallment> preserved = new ArrayList<>();
    List<ReservationInstallment> unpaid = new ArrayList<>();
    Set<UUID> fullyPaidIds = new java.util.HashSet<>();
    Set<UUID> partiallyPaidIds = new java.util.HashSet<>();
    Set<UUID> preservedIds = new java.util.HashSet<>();

    for (ReservationInstallment inst : existing) {
      BigDecimal confirmedPaid =
          paidByInstallmentId.getOrDefault(inst.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
      BigDecimal instAmount = inst.getAmount().setScale(2, RoundingMode.HALF_UP);
      if (confirmedPaid.compareTo(ZERO) > 0) {
        if (instAmount.subtract(confirmedPaid).compareTo(ZERO) <= 0) {
          fullyPaid.add(inst);
          fullyPaidIds.add(inst.getId());
        } else {
          partiallyPaid.add(inst);
          partiallyPaidIds.add(inst.getId());
        }
        preserved.add(inst);
        preservedIds.add(inst.getId());
      } else {
        unpaid.add(inst);
      }
    }

    // Identify unpaid installments that still hold historical (cancelled/refunded) payment records
    // or allocations so they are reused rather than deleted.
    Set<UUID> installmentsWithAnyPaymentRecord = new java.util.HashSet<>();
    for (ReservationPayment p :
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservationId)) {
      if (p.getReservationInstallmentId() != null) {
        installmentsWithAnyPaymentRecord.add(p.getReservationInstallmentId());
      }
    }
    for (PaymentAllocation pa :
        paymentAllocationRepository.findAllByCompanyIdAndReservationId(companyId, reservationId)) {
      installmentsWithAnyPaymentRecord.add(pa.getInstallmentId());
    }
    List<ReservationInstallment> unpaidWithPaymentRecords =
        unpaid.stream()
            .filter(u -> installmentsWithAnyPaymentRecord.contains(u.getId()))
            .toList();

    // Special case: a down payment recorded during reconfiguration fully settles the remaining
    // balance — preserve paid installments, settle partially paid installments, remove free unpaid
    // installments, and zero out any cancelled-history unpaid rows so zero open debt remains.
    if (totalOutstandingBalance.compareTo(ZERO) == 0 && newDownPayment.compareTo(ZERO) > 0) {
      List<ReservationInstallment> freeUnpaidToDelete =
          unpaid.stream()
              .filter(u -> !installmentsWithAnyPaymentRecord.contains(u.getId()))
              .toList();
      if (!freeUnpaidToDelete.isEmpty()) {
        Set<UUID> toDeleteIds =
            freeUnpaidToDelete.stream()
                .map(ReservationInstallment::getId)
                .collect(Collectors.toSet());
        List<br.com.financial.payment.entity.InstallmentBalanceAdjustment> obsoleteAdjustments =
            balanceAdjustmentRepository
                .findAllByCompanyIdAndReservationIdOrderByCreatedAtAsc(companyId, reservationId)
                .stream()
                .filter(
                    adj ->
                        toDeleteIds.contains(adj.getSourceInstallmentId())
                            || toDeleteIds.contains(adj.getTargetInstallmentId()))
                .toList();
        if (!obsoleteAdjustments.isEmpty()) {
          balanceAdjustmentRepository.deleteAll(obsoleteAdjustments);
          balanceAdjustmentRepository.flush();
        }
        reservationInstallmentRepository.deleteAll(freeUnpaidToDelete);
        reservationInstallmentRepository.flush();
      }
      List<ReservationInstallment> toSave = new ArrayList<>();
      for (ReservationInstallment inst : partiallyPaid) {
        BigDecimal confirmedPaid =
            paidByInstallmentId.getOrDefault(inst.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
        inst.setAmount(confirmedPaid);
        toSave.add(inst);
      }
      for (ReservationInstallment inst : unpaidWithPaymentRecords) {
        inst.setAmount(ZERO);
        toSave.add(inst);
      }
      if (!toSave.isEmpty()) {
        reservationInstallmentRepository.saveAllAndFlush(toSave);
      }
      reservation.setUpdatedAt(Instant.now(clock));
      reservation = reservationRepository.saveAndFlush(reservation);
      return loadEnrichedResponse(companyId, reservation);
    }

    // Validate any explicitly provided installment IDs up front before recalculation.
    if (request.installments() != null && !request.installments().isEmpty()) {
      Set<UUID> seenIds = new java.util.HashSet<>();
      for (ReservationInstallmentInputRequest in : request.installments()) {
        if (in.id() != null) {
          if (!existingById.containsKey(in.id())) {
            throw new ResourceNotFoundException(
                "Installment not found in this reservation: " + in.id());
          }
          if (!seenIds.add(in.id())) {
            throw new BadRequestException("Duplicate installment ID in schedule: " + in.id());
          }
          if (preservedIds.contains(in.id())) {
            throw new ConflictException(
                "Paid and partially paid installments are preserved automatically and cannot be modified during reconfiguration");
          }
        }
      }
    }

    Integer effectivePaymentDay =
        request.paymentDay() != null ? request.paymentDay() : reservation.getPaymentDay();
    List<GeneratedInstallment> newOutstandingSchedule;

    if (targetMode == InstallmentConfigurationMode.EQUAL) {
      int count =
          request.installmentCount() != null
              ? request.installmentCount()
              : (request.installments() != null && !request.installments().isEmpty()
                  ? request.installments().size()
                  : Math.max(1, unpaid.size()));
      if (count < 1 || count > 120) {
        throw new BadRequestException("Installment count must be between 1 and 120");
      }
      LocalDate firstUnpaidDueDate =
          unpaid.stream()
              .map(ReservationInstallment::getDueDate)
              .filter(java.util.Objects::nonNull)
              .findFirst()
              .orElse(null);
      LocalDate anchorDate =
          request.firstDueDate() != null
              ? request.firstDueDate()
              : (firstUnpaidDueDate != null ? firstUnpaidDueDate : LocalDate.now(clock));
      boolean applyDates = request.firstDueDate() != null || firstUnpaidDueDate != null;

      List<GeneratedInstallment> equalGen =
          installmentCalculationService.generateScheduleWithFinalRounding(
              totalOutstandingBalance,
              count,
              anchorDate,
              request.installmentIntervalDays(),
              effectivePaymentDay);
      newOutstandingSchedule = new ArrayList<>(equalGen.size());
      for (int i = 0; i < equalGen.size(); i++) {
        GeneratedInstallment g = equalGen.get(i);
        UUID matchedId = null;
        String desc = null;
        LocalDate dueDate = applyDates ? g.dueDate() : null;
        if (request.installments() != null && i < request.installments().size()) {
          ReservationInstallmentInputRequest in = request.installments().get(i);
          if (in.id() != null && existingById.containsKey(in.id())) {
            matchedId = in.id();
          }
          if (in.dueDate() != null) {
            dueDate = in.dueDate();
          }
          desc = trimDescription(in.description());
        }
        newOutstandingSchedule.add(
            new GeneratedInstallment(
                g.installmentNumber(), g.amount(), dueDate, false, desc, matchedId));
      }
    } else {
      if (request.installments() == null || request.installments().isEmpty()) {
        throw new BadRequestException("Custom installment schedule requires at least one installment");
      }
      List<CustomInstallmentSpec> specs = new ArrayList<>(request.installments().size());
      for (ReservationInstallmentInputRequest in : request.installments()) {
        specs.add(
            new CustomInstallmentSpec(
                in.id(),
                in.amount(),
                Boolean.TRUE.equals(in.manualAmount()),
                in.dueDate(),
                in.description()));
      }
      ScheduleCalculationSummary calc =
          installmentCalculationService.generateCustomSchedule(
              totalOutstandingBalance,
              specs,
              request.firstDueDate(),
              request.installmentIntervalDays(),
              effectivePaymentDay);
      newOutstandingSchedule = calc.installments();
    }

    // Verify financial integrity invariants BEFORE any persistence mutation:
    BigDecimal newOutstandingSum = ZERO;
    for (GeneratedInstallment g : newOutstandingSchedule) {
      if (g.amount() == null || g.amount().compareTo(ZERO) <= 0) {
        throw new BadRequestException("Each new installment amount must be greater than zero");
      }
      newOutstandingSum = newOutstandingSum.add(g.amount()).setScale(2, RoundingMode.HALF_UP);
    }
    if (newOutstandingSum.compareTo(totalOutstandingBalance) != 0) {
      throw new IllegalStateException(
          "New outstanding schedule total ("
              + newOutstandingSum
              + ") does not match expected outstanding balance ("
              + totalOutstandingBalance
              + ")");
    }
    if (totalRecordedPayments.add(newOutstandingSum).compareTo(agreedTotal) != 0) {
      throw new IllegalStateException(
          "Financial integrity invariant violated: payments ("
              + totalRecordedPayments
              + ") + outstanding ("
              + newOutstandingSum
              + ") != total sale amount ("
              + agreedTotal
              + ")");
    }

    // Reuse existing unpaid installments (prioritizing ones with historical cancelled/refunded
    // payment records so historical payment rows are never deleted or orphaned).
    Set<UUID> claimedUnpaidIds = new java.util.HashSet<>();
    for (GeneratedInstallment g : newOutstandingSchedule) {
      if (g.existingId() != null) {
        claimedUnpaidIds.add(g.existingId());
      }
    }
    List<ReservationInstallment> unclaimedUnpaidWithPayments =
        unpaidWithPaymentRecords.stream()
            .filter(u -> !claimedUnpaidIds.contains(u.getId()))
            .toList();
    List<ReservationInstallment> unclaimedFreeUnpaid =
        unpaid.stream()
            .filter(
                u ->
                    !claimedUnpaidIds.contains(u.getId())
                        && !installmentsWithAnyPaymentRecord.contains(u.getId()))
            .toList();

    int withPaymentsCursor = 0;
    int freeUnpaidCursor = 0;
    List<GeneratedInstallment> alignedNewSchedule = new ArrayList<>(newOutstandingSchedule.size());
    for (GeneratedInstallment g : newOutstandingSchedule) {
      UUID targetId = g.existingId();
      if (targetId == null) {
        if (withPaymentsCursor < unclaimedUnpaidWithPayments.size()) {
          targetId = unclaimedUnpaidWithPayments.get(withPaymentsCursor++).getId();
          claimedUnpaidIds.add(targetId);
        } else if (freeUnpaidCursor < unclaimedFreeUnpaid.size()) {
          targetId = unclaimedFreeUnpaid.get(freeUnpaidCursor++).getId();
          claimedUnpaidIds.add(targetId);
        }
      }
      alignedNewSchedule.add(
          new GeneratedInstallment(
              g.installmentNumber(),
              g.amount(),
              g.dueDate(),
              g.manualAmount(),
              g.description(),
              targetId));
    }

    if (withPaymentsCursor < unclaimedUnpaidWithPayments.size()) {
      throw new ConflictException(
          "Cannot reduce unpaid installments below the number of installments with historical payment records ("
              + unpaidWithPaymentRecords.size()
              + ")");
    }

    // Delete unclaimed free unpaid installments. Clean up only obsolete balance adjustment rows
    // referencing deleted free unpaid rows; NEVER delete payments or payment_allocations.
    List<ReservationInstallment> toDeleteUnpaid =
        unpaid.stream().filter(u -> !claimedUnpaidIds.contains(u.getId())).toList();
    if (!toDeleteUnpaid.isEmpty()) {
      Set<UUID> toDeleteUnpaidIds =
          toDeleteUnpaid.stream().map(ReservationInstallment::getId).collect(Collectors.toSet());
      List<br.com.financial.payment.entity.InstallmentBalanceAdjustment> obsoleteAdjustments =
          balanceAdjustmentRepository
              .findAllByCompanyIdAndReservationIdOrderByCreatedAtAsc(companyId, reservationId)
              .stream()
              .filter(
                  adj ->
                      toDeleteUnpaidIds.contains(adj.getSourceInstallmentId())
                          || toDeleteUnpaidIds.contains(adj.getTargetInstallmentId()))
              .toList();
      if (!obsoleteAdjustments.isEmpty()) {
        balanceAdjustmentRepository.deleteAll(obsoleteAdjustments);
        balanceAdjustmentRepository.flush();
      }
      reservationInstallmentRepository.deleteAll(toDeleteUnpaid);
      reservationInstallmentRepository.flush();
    }

    // Assign final sequential installment numbers:
    //   1 .. K       -> preserved historical installments (fully paid & partially paid)
    //   K+1 .. K+M   -> newly configured outstanding installments
    int tempOffset =
        Math.max(
            10000,
            existing.stream().mapToInt(ReservationInstallment::getInstallmentNumber).max().orElse(0)
                + 1000);
    List<ReservationInstallment> toTempOffset = new ArrayList<>();
    List<ReservationInstallment> toSave = new ArrayList<>();

    int nextNumber = 1;
    for (ReservationInstallment inst : preserved) {
      int targetNumber = nextNumber++;
      boolean numberChanged = inst.getInstallmentNumber() != targetNumber;
      if (fullyPaidIds.contains(inst.getId())) {
        // Fully paid installments must remain 100% untouched unless re-indexing is strictly needed.
        if (numberChanged) {
          inst.setInstallmentNumber(tempOffset + targetNumber);
          toTempOffset.add(inst);
        }
      } else if (partiallyPaidIds.contains(inst.getId())) {
        // Partially paid installment: preserve originalAmount, dueDate, manualAmount, description,
        // and all historical payment records; settle current amount to confirmedPaidAmount so its
        // unpaid balance moves into the new schedule without duplicating debt.
        if (numberChanged) {
          inst.setInstallmentNumber(tempOffset + targetNumber);
          toTempOffset.add(inst);
        }
      }
    }

    for (GeneratedInstallment g : alignedNewSchedule) {
      int targetNumber = nextNumber++;
      if (g.existingId() != null) {
        ReservationInstallment entity = existingById.get(g.existingId());
        if (entity.getInstallmentNumber() != targetNumber) {
          entity.setInstallmentNumber(tempOffset + targetNumber);
          toTempOffset.add(entity);
        }
      }
    }

    if (!toTempOffset.isEmpty()) {
      reservationInstallmentRepository.saveAllAndFlush(toTempOffset);
    }

    // Apply final state for preserved rows (skipping untouched fully paid rows entirely) and new rows
    nextNumber = 1;
    for (ReservationInstallment inst : preserved) {
      int targetNumber = nextNumber++;
      boolean numberChanged = inst.getInstallmentNumber() != targetNumber;
      if (fullyPaidIds.contains(inst.getId())) {
        if (numberChanged) {
          inst.setInstallmentNumber(targetNumber);
          toSave.add(inst);
        }
      } else if (partiallyPaidIds.contains(inst.getId())) {
        BigDecimal confirmedPaid =
            paidByInstallmentId.getOrDefault(inst.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
        boolean amountChanged = inst.getAmount().setScale(2, RoundingMode.HALF_UP).compareTo(confirmedPaid) != 0;
        if (numberChanged || amountChanged) {
          inst.setInstallmentNumber(targetNumber);
          inst.setAmount(confirmedPaid);
          toSave.add(inst);
        }
      }
    }

    for (GeneratedInstallment g : alignedNewSchedule) {
      int targetNumber = nextNumber++;
      ReservationInstallment entity;
      if (g.existingId() != null) {
        entity = existingById.get(g.existingId());
      } else {
        entity = new ReservationInstallment();
        entity.setCompanyId(companyId);
        entity.setReservationId(reservationId);
      }
      entity.setInstallmentNumber(targetNumber);
      entity.setAmount(g.amount());
      entity.setOriginalAmount(g.amount());
      entity.setDueDate(g.dueDate());
      entity.setManualAmount(g.manualAmount());
      entity.setDescription(g.description());
      toSave.add(entity);
    }

    if (!toSave.isEmpty()) {
      reservationInstallmentRepository.saveAllAndFlush(toSave);
    }

    if (request.paymentDay() != null) {
      reservation.setPaymentDay(request.paymentDay());
    }
    reservation.setInstallmentConfigurationMode(targetMode);
    reservation.setUpdatedAt(Instant.now(clock));
    reservation = reservationRepository.saveAndFlush(reservation);

    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional
  public ReservationPaymentResponse registerPayment(
      UUID reservationId, CreateReservationPaymentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReservationPayment payment =
        paymentAllocationService.registerPayment(
            companyId,
            reservationId,
            request.reservationInstallmentId(),
            request.amount(),
            request.paymentMethod(),
            request.paymentDate(),
            request.transactionReference(),
            request.notes(),
            request.allocationStrategy(),
            request.remainingBalanceStrategy());

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
    return toEnrichedPaymentResponse(companyId, reservation, payment, null);
  }

  @Transactional
  public ReservationPaymentResponse updatePayment(
      UUID reservationId, UUID paymentId, UpdateReservationPaymentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReservationPayment payment =
        paymentAllocationService.updatePayment(
            companyId,
            reservationId,
            paymentId,
            request.reservationInstallmentId(),
            request.amount(),
            request.paymentMethod(),
            request.paymentDate(),
            request.transactionReference(),
            request.notes(),
            request.allocationStrategy(),
            request.remainingBalanceStrategy());

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
    return toEnrichedPaymentResponse(companyId, reservation, payment, null);
  }

  @Transactional
  public ReservationPaymentResponse cancelPayment(
      UUID reservationId, UUID paymentId, PaymentActionRequest request) {
    return transitionPaymentStatus(reservationId, paymentId, PaymentStatus.CANCELLED, request);
  }

  @Transactional
  public ReservationPaymentResponse refundPayment(
      UUID reservationId, UUID paymentId, PaymentActionRequest request) {
    return transitionPaymentStatus(reservationId, paymentId, PaymentStatus.REFUNDED, request);
  }

  @Transactional
  public void deletePayment(UUID reservationId, UUID paymentId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    paymentAllocationService.deletePayment(companyId, reservationId, paymentId);
  }

  @Transactional
  public ReservationResponse cancelReservation(UUID reservationId) {
    return updateStatus(
        reservationId, new UpdateReservationStatusRequest(ReservationStatus.CANCELLED, null, null));
  }

  @Transactional
  public void deleteReservation(UUID reservationId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus() != ReservationStatus.CANCELLED) {
      throw new ConflictException(
          "Only cancelled reservations or sales can be permanently deleted");
    }

    if (reservation.isStockAllocated()) {
      List<ReservationItem> items =
          reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
              companyId, reservationId);
      inventoryService.releaseStockForReservation(
          companyId, reservationId, aggregateQuantities(items));
      reservation.setStockAllocated(false);
    }

    balanceAdjustmentRepository.deleteAllByCompanyIdAndReservationId(companyId, reservationId);
    paymentAllocationRepository.deleteAllByCompanyIdAndReservationId(companyId, reservationId);
    reservationPaymentRepository.deleteAllByCompanyIdAndReservationId(companyId, reservationId);
    reservationInstallmentRepository.deleteAllByCompanyIdAndReservationId(companyId, reservationId);
    reservationItemRepository.deleteAllByCompanyIdAndReservationId(companyId, reservationId);
    reservationStatusHistoryRepository.deleteAllByCompanyIdAndReservationId(
        companyId, reservationId);
    stockMovementRepository.deleteAllByCompanyIdAndReservationId(companyId, reservationId);

    reservationRepository.delete(reservation);
    reservationRepository.flush();
  }

  private ReservationPaymentResponse transitionPaymentStatus(
      UUID reservationId,
      UUID paymentId,
      PaymentStatus targetStatus,
      PaymentActionRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ReservationPayment payment =
        paymentAllocationService.transitionPaymentStatus(
            companyId,
            reservationId,
            paymentId,
            targetStatus,
            request != null ? request.notes() : null);

    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyId(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
    return toEnrichedPaymentResponse(companyId, reservation, payment, null);
  }

  @Transactional(readOnly = true)
  public List<ReservationPaymentResponse> listPayments(
      UUID reservationId, PaymentStatus status, PaymentMethod paymentMethod) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<ReservationPayment> allPayments;
    if (reservationId != null) {
      reservationRepository
          .findByIdAndCompanyId(reservationId, companyId)
          .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
      allPayments =
          reservationPaymentRepository
              .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                  companyId, reservationId);
    } else {
      allPayments =
          reservationPaymentRepository.findAllByCompanyIdOrderByPaymentDateDescCreatedAtDesc(
              companyId);
    }

    if (allPayments.isEmpty()) {
      return List.of();
    }

    Set<UUID> reservationIds =
        allPayments.stream().map(ReservationPayment::getReservationId).collect(Collectors.toSet());
    Map<UUID, Reservation> reservationsById = new LinkedHashMap<>();
    for (Reservation res : reservationRepository.findAllById(reservationIds)) {
      if (companyId.equals(res.getCompanyId())) {
        reservationsById.put(res.getId(), res);
      }
    }

    Map<UUID, List<ReservationInstallment>> installmentsByReservationId =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
                companyId, reservationIds)
            .stream()
            .collect(Collectors.groupingBy(ReservationInstallment::getReservationId));

    Map<UUID, Integer> installmentNumberById = new LinkedHashMap<>();
    for (List<ReservationInstallment> list : installmentsByReservationId.values()) {
      for (ReservationInstallment ri : list) {
        installmentNumberById.put(ri.getId(), ri.getInstallmentNumber());
      }
    }

    Map<UUID, List<ReservationPayment>> paymentsByReservationId =
        allPayments.stream().collect(Collectors.groupingBy(ReservationPayment::getReservationId));

    List<UUID> allInstallmentIds =
        installmentsByReservationId.values().stream()
            .flatMap(List::stream)
            .map(ReservationInstallment::getId)
            .toList();
    Map<UUID, BigDecimal> paidByInstallmentId =
        allInstallmentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, allInstallmentIds);

    List<UUID> allPaymentIds = allPayments.stream().map(ReservationPayment::getId).toList();
    Map<UUID, List<PaymentAllocation>> allocationsByPaymentId =
        allPaymentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository
                .findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(
                    companyId, allPaymentIds)
                .stream()
                .collect(Collectors.groupingBy(PaymentAllocation::getPaymentId));

    Map<UUID, PaymentPosition> positionsByPaymentId = new LinkedHashMap<>();
    for (UUID resId : reservationIds) {
      Reservation res = reservationsById.get(resId);
      if (res != null) {
        positionsByPaymentId.putAll(
            PaymentSequenceCalculator.computeForReservation(
                res,
                installmentsByReservationId.getOrDefault(resId, List.of()),
                paymentsByReservationId.getOrDefault(resId, List.of()),
                paidByInstallmentId));
      }
    }

    return allPayments.stream()
        .filter(p -> status == null || p.getStatus() == status)
        .filter(p -> paymentMethod == null || p.getPaymentMethod() == paymentMethod)
        .map(
            p -> {
              Reservation res = reservationsById.get(p.getReservationId());
              List<ReservationInstallment> resInstallments =
                  installmentsByReservationId.getOrDefault(p.getReservationId(), List.of());
              Integer instNum =
                  p.getReservationInstallmentId() != null
                      ? installmentNumberById.get(p.getReservationInstallmentId())
                      : null;
              Integer totalInst =
                  instNum != null && !resInstallments.isEmpty() ? resInstallments.size() : null;
              PaymentPosition pos = positionsByPaymentId.get(p.getId());
              List<PaymentAllocationItemResponse> allocResponses =
                  allocationsByPaymentId.getOrDefault(p.getId(), List.of()).stream()
                      .map(
                          a ->
                              new PaymentAllocationItemResponse(
                                  a.getInstallmentId(),
                                  installmentNumberById.get(a.getInstallmentId()),
                                  a.getAllocatedAmount(),
                                  a.getAllocationOrder()))
                      .toList();
              return reservationMapper.toPaymentResponse(
                  p,
                  res != null ? res.getReservationNumber() : null,
                  instNum,
                  totalInst,
                  pos != null ? pos.paymentNumber() : null,
                  pos != null ? pos.expectedPayments() : null,
                  res != null ? res.getStatus() : null,
                  res != null ? res.getOrigin() : null,
                  allocResponses);
            })
        .toList();
  }

  private ReservationPaymentResponse toEnrichedPaymentResponse(
      UUID companyId,
      Reservation reservation,
      ReservationPayment payment,
      ReservationInstallment knownInstallment) {
    List<ReservationInstallment> allInstallments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservation.getId());
    List<ReservationPayment> allPayments =
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservation.getId());

    Integer installmentNumber = null;
    Integer totalInstallments = null;
    if (payment.getReservationInstallmentId() != null) {
      totalInstallments = allInstallments.isEmpty() ? null : allInstallments.size();
      if (knownInstallment != null) {
        installmentNumber = knownInstallment.getInstallmentNumber();
      } else {
        for (ReservationInstallment ri : allInstallments) {
          if (ri.getId().equals(payment.getReservationInstallmentId())) {
            installmentNumber = ri.getInstallmentNumber();
            break;
          }
        }
      }
    }

    Map<UUID, Integer> installmentNumberById =
        allInstallments.stream()
            .collect(
                Collectors.toMap(
                    ReservationInstallment::getId, ReservationInstallment::getInstallmentNumber));
    List<UUID> allInstallmentIds =
        allInstallments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidByInstallmentId =
        allInstallmentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, allInstallmentIds);
    List<PaymentAllocationItemResponse> allocResponses =
        paymentAllocationRepository
            .findAllByCompanyIdAndPaymentIdOrderByAllocationOrderAsc(companyId, payment.getId())
            .stream()
            .map(
                a ->
                    new PaymentAllocationItemResponse(
                        a.getInstallmentId(),
                        installmentNumberById.get(a.getInstallmentId()),
                        a.getAllocatedAmount(),
                        a.getAllocationOrder()))
            .toList();

    Map<UUID, PaymentPosition> positions =
        PaymentSequenceCalculator.computeForReservation(
            reservation, allInstallments, allPayments, paidByInstallmentId);
    PaymentPosition pos = positions.get(payment.getId());
    return reservationMapper.toPaymentResponse(
        payment,
        reservation.getReservationNumber(),
        installmentNumber,
        totalInstallments,
        pos != null ? pos.paymentNumber() : null,
        pos != null ? pos.expectedPayments() : null,
        reservation.getStatus(),
        reservation.getOrigin(),
        allocResponses);
  }

  private ReservationResponse loadEnrichedResponse(UUID companyId, Reservation reservation) {
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(reservation.getCustomerId(), companyId)
            .orElse(null);
    List<ReservationItem> items =
        reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
            companyId, reservation.getId());
    List<ReservationInstallment> installments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservation.getId());
    List<UUID> installmentIds =
        installments.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidByInstallmentId =
        installmentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
                companyId, installmentIds);
    List<ReservationPayment> payments =
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservation.getId());
    List<UUID> paymentIds = payments.stream().map(ReservationPayment::getId).toList();
    Map<UUID, List<PaymentAllocation>> allocationsByPaymentId =
        paymentIds.isEmpty()
            ? Map.of()
            : paymentAllocationRepository
                .findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(
                    companyId, paymentIds)
                .stream()
                .collect(Collectors.groupingBy(PaymentAllocation::getPaymentId));
    List<ReservationStatusHistory> history =
        reservationStatusHistoryRepository
            .findAllByCompanyIdAndReservationIdOrderByChangedAtAscIdAsc(
                companyId, reservation.getId());
    ReservationFinancialSummary summary = summarizePayments(reservation, payments);
    return reservationMapper.toResponse(
        reservation,
        customer,
        items,
        installments,
        paidByInstallmentId,
        payments,
        allocationsByPaymentId,
        summary,
        history);
  }

  private ReservationFinancialSummary summarizePayments(
      Reservation reservation, List<ReservationPayment> payments) {
    BigDecimal confirmedPaid = ZERO;
    int confirmedCount = 0;
    for (ReservationPayment payment : payments) {
      if (payment.getStatus() == PaymentStatus.CONFIRMED) {
        confirmedPaid = confirmedPaid.add(payment.getAmount());
        confirmedCount++;
      }
    }
    return calculationService.calculate(
        reservation.getStatus(), reservation.getTotalAmount(), confirmedPaid, confirmedCount);
  }

  private ReservationStatusHistory recordStatusChange(
      UUID companyId,
      UUID reservationId,
      ReservationStatus fromStatus,
      ReservationStatus toStatus,
      String changedBy,
      String reason) {
    ReservationStatusHistory entry = new ReservationStatusHistory();
    entry.setCompanyId(companyId);
    entry.setReservationId(reservationId);
    entry.setFromStatus(fromStatus);
    entry.setToStatus(toStatus);
    entry.setChangedBy(changedBy);
    entry.setReason(reason);
    entry.setChangedAt(Instant.now(clock));
    return reservationStatusHistoryRepository.save(entry);
  }

  private static String resolveCurrentActorEmail() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null
        && authentication.getPrincipal() instanceof AuthenticatedPrincipal principal) {
      return principal.email();
    }
    return null;
  }

  private static Map<UUID, Integer> aggregateQuantities(List<ReservationItem> items) {
    Map<UUID, Integer> quantities = new LinkedHashMap<>();
    for (ReservationItem item : items) {
      quantities.merge(item.getProductId(), item.getQuantity(), Integer::sum);
    }
    return quantities;
  }

  private List<GeneratedInstallment> resolveInitialInstallments(
      BigDecimal targetAmount,
      InstallmentConfigurationMode mode,
      CreateReservationRequest request,
      boolean useFinalRounding) {
    if (request.installments() != null && !request.installments().isEmpty()) {
      if (mode == InstallmentConfigurationMode.EQUAL) {
        LocalDate anchorDate =
            request.firstDueDate() != null ? request.firstDueDate() : LocalDate.now(clock);
        List<GeneratedInstallment> equal =
            useFinalRounding
                ? installmentCalculationService.generateScheduleWithFinalRounding(
                    targetAmount,
                    request.installments().size(),
                    anchorDate,
                    request.installmentIntervalDays(),
                    request.paymentDay())
                : installmentCalculationService.generateSchedule(
                    targetAmount,
                    request.installments().size(),
                    anchorDate,
                    request.installmentIntervalDays(),
                    request.paymentDay());
        List<GeneratedInstallment> merged = new ArrayList<>(equal.size());
        for (int i = 0; i < equal.size(); i++) {
          GeneratedInstallment g = equal.get(i);
          ReservationInstallmentInputRequest in = request.installments().get(i);
          LocalDate dueDate =
              in.dueDate() != null
                  ? in.dueDate()
                  : (request.firstDueDate() != null ? g.dueDate() : null);
          merged.add(
              new GeneratedInstallment(
                  g.installmentNumber(),
                  g.amount(),
                  dueDate,
                  false,
                  trimDescription(in.description()),
                  null));
        }
        return merged;
      }

      List<CustomInstallmentSpec> specs =
          request.installments().stream()
              .map(
                  in ->
                      new CustomInstallmentSpec(
                          null,
                          in.amount(),
                          Boolean.TRUE.equals(in.manualAmount()),
                          in.dueDate(),
                          in.description()))
              .toList();
      return installmentCalculationService
          .generateCustomSchedule(
              targetAmount,
              specs,
              request.firstDueDate(),
              request.installmentIntervalDays(),
              request.paymentDay())
          .installments();
    }

    if (request.installmentCount() != null && request.installmentCount() >= 1) {
      LocalDate anchorDate =
          request.firstDueDate() != null ? request.firstDueDate() : LocalDate.now(clock);
      List<GeneratedInstallment> generated =
          useFinalRounding
              ? installmentCalculationService.generateScheduleWithFinalRounding(
                  targetAmount,
                  request.installmentCount(),
                  anchorDate,
                  request.installmentIntervalDays(),
                  request.paymentDay())
              : installmentCalculationService.generateSchedule(
                  targetAmount,
                  request.installmentCount(),
                  anchorDate,
                  request.installmentIntervalDays(),
                  request.paymentDay());
      if (request.firstDueDate() == null) {
        return generated.stream()
            .map(
                g ->
                    new GeneratedInstallment(
                        g.installmentNumber(),
                        g.amount(),
                        null,
                        false,
                        g.description(),
                        null))
            .toList();
      }
      return generated;
    }

    return List.of();
  }

  private static BigDecimal normalizeOptionalDownPayment(BigDecimal raw) {
    if (raw == null) {
      return ZERO;
    }
    BigDecimal normalized;
    if (raw.scale() > 2) {
      try {
        normalized = raw.setScale(2, RoundingMode.UNNECESSARY);
      } catch (ArithmeticException ex) {
        throw new BadRequestException(
            "Down payment amount must have at most two decimal places: " + raw.toPlainString());
      }
    } else {
      normalized = raw.setScale(2, RoundingMode.UNNECESSARY);
    }
    if (normalized.compareTo(ZERO) < 0) {
      throw new BadRequestException("Down payment amount cannot be negative");
    }
    return normalized;
  }

  private static ReservationPayment buildDownPaymentEntity(
      UUID companyId,
      UUID reservationId,
      BigDecimal amount,
      PaymentMethod paymentMethod,
      Instant paymentDate,
      String transactionReference,
      String notes) {
    ReservationPayment dp = new ReservationPayment();
    dp.setCompanyId(companyId);
    dp.setReservationId(reservationId);
    dp.setReservationInstallmentId(null);
    dp.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
    dp.setPaymentMethod(paymentMethod);
    dp.setPaymentDate(paymentDate);
    dp.setStatus(PaymentStatus.CONFIRMED);
    dp.setDownPayment(true);
    dp.setTransactionReference(trimToNull(transactionReference));
    dp.setNotes(StringUtils.hasText(notes) ? notes.trim() : "Entrada");
    return dp;
  }

  private void recalculateExistingInstallmentsOnTotalChange(
      UUID companyId, Reservation reservation, BigDecimal nextTotal) {
    List<ReservationInstallment> existing =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservation.getId());
    if (existing.isEmpty()) {
      return;
    }

    List<UUID> existingIds = existing.stream().map(ReservationInstallment::getId).toList();
    Map<UUID, BigDecimal> paidByInst =
        paymentAllocationRepository.findConfirmedPaidTotalsByInstallmentMap(
            companyId, existingIds);
    BigDecimal totalConfirmedPaid =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservation.getId())
            .setScale(2, RoundingMode.HALF_UP);

    // Exclude fully paid installments from any modification when the agreed sale total changes.
    List<ReservationInstallment> open = new ArrayList<>();
    BigDecimal fullyPaidSum = ZERO;
    BigDecimal allocatedConfirmedSum = ZERO;
    for (ReservationInstallment cur : existing) {
      BigDecimal paid =
          paidByInst.getOrDefault(cur.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
      BigDecimal amt = cur.getAmount().setScale(2, RoundingMode.HALF_UP);
      allocatedConfirmedSum = allocatedConfirmedSum.add(paid);
      if (paid.compareTo(ZERO) > 0 && amt.subtract(paid).compareTo(ZERO) <= 0) {
        fullyPaidSum = fullyPaidSum.add(amt);
      } else {
        open.add(cur);
      }
    }

    BigDecimal unassignedConfirmedPaid =
        totalConfirmedPaid.subtract(allocatedConfirmedSum).max(ZERO).setScale(2, RoundingMode.HALF_UP);
    BigDecimal openTargetTotal =
        nextTotal.subtract(fullyPaidSum).subtract(unassignedConfirmedPaid).setScale(2, RoundingMode.HALF_UP);
    if (openTargetTotal.compareTo(ZERO) < 0) {
      throw new ConflictException(
          "Cannot update total amount below the sum of fully paid installments and recorded payments");
    }

    if (open.isEmpty()) {
      if (openTargetTotal.compareTo(ZERO) > 0) {
        int nextNumber =
            existing.stream().mapToInt(ReservationInstallment::getInstallmentNumber).max().orElse(0)
                + 1;
        ReservationInstallment additional = new ReservationInstallment();
        additional.setCompanyId(companyId);
        additional.setReservationId(reservation.getId());
        additional.setInstallmentNumber(nextNumber);
        additional.setAmount(openTargetTotal);
        additional.setOriginalAmount(openTargetTotal);
        additional.setDueDate(null);
        additional.setManualAmount(false);
        reservationInstallmentRepository.saveAndFlush(additional);
      }
      return;
    }

    if (openTargetTotal.compareTo(ZERO) == 0) {
      for (ReservationInstallment cur : open) {
        BigDecimal paidForInst =
            paidByInst.getOrDefault(cur.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
        if (paidForInst.compareTo(ZERO) > 0) {
          throw new ConflictException(
              "Cannot update total amount because installment #"
                  + cur.getInstallmentNumber()
                  + " already has confirmed payments ("
                  + paidForInst
                  + ")");
        }
      }
      reservationInstallmentRepository.deleteAll(open);
      reservationInstallmentRepository.flush();
      return;
    }

    boolean anyManual = open.stream().anyMatch(ReservationInstallment::isManualAmount);
    InstallmentConfigurationMode mode =
        reservation.getInstallmentConfigurationMode() != null
            ? reservation.getInstallmentConfigurationMode()
            : InstallmentConfigurationMode.EQUAL;

    List<GeneratedInstallment> recalculated;
    if (mode == InstallmentConfigurationMode.EQUAL && !anyManual) {
      LocalDate anchor =
          open.getFirst().getDueDate() != null
              ? open.getFirst().getDueDate()
              : LocalDate.now(clock);
      List<GeneratedInstallment> equal =
          installmentCalculationService.generateSchedule(
              openTargetTotal, open.size(), anchor, null, reservation.getPaymentDay());
      recalculated = new ArrayList<>(equal.size());
      for (int i = 0; i < equal.size(); i++) {
        ReservationInstallment cur = open.get(i);
        recalculated.add(
            new GeneratedInstallment(
                cur.getInstallmentNumber(),
                equal.get(i).amount(),
                cur.getDueDate(),
                false,
                cur.getDescription(),
                cur.getId()));
      }
    } else {
      List<CustomInstallmentSpec> specs =
          open.stream()
              .map(
                  cur ->
                      new CustomInstallmentSpec(
                          cur.getId(),
                          cur.getAmount(),
                          cur.isManualAmount(),
                          cur.getDueDate(),
                          cur.getDescription()))
              .toList();
      recalculated =
          installmentCalculationService
              .generateCustomSchedule(
                  openTargetTotal, specs, null, null, reservation.getPaymentDay())
              .installments();
    }

    for (int i = 0; i < open.size(); i++) {
      ReservationInstallment cur = open.get(i);
      BigDecimal newAmt = recalculated.get(i).amount();
      BigDecimal paidForInst =
          paidByInst.getOrDefault(cur.getId(), ZERO).setScale(2, RoundingMode.HALF_UP);
      if (paidForInst.compareTo(newAmt) > 0) {
        throw new ConflictException(
            "Cannot update total amount because installment #"
                + cur.getInstallmentNumber()
                + " would be reduced to "
                + newAmt
                + ", which is lower than its confirmed payments ("
                + paidForInst
                + ")");
      }
      cur.setAmount(newAmt);
      if (paidForInst.compareTo(ZERO) == 0) {
        cur.setOriginalAmount(newAmt);
      }
    }
    reservationInstallmentRepository.saveAll(open);
  }

  private static String trimDescription(String value) {
    if (!StringUtils.hasText(value)) {
      return null;
    }
    String t = value.trim();
    return t.length() > 180 ? t.substring(0, 180) : t;
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
