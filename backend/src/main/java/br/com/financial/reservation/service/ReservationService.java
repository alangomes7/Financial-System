package br.com.financial.reservation.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.ReservationSummaryResponse;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationItem;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.mapper.ReservationMapper;
import br.com.financial.reservation.repository.ReservationItemRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.reservation.service.ReservationCalculationService.ReservationFinancialSummary;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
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
public class ReservationService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private final ReservationRepository reservationRepository;
  private final ReservationItemRepository reservationItemRepository;
  private final ReservationPaymentRepository reservationPaymentRepository;
  private final CustomerRepository customerRepository;
  private final ProductRepository productRepository;
  private final InventoryService inventoryService;
  private final ReservationCalculationService calculationService;
  private final ReservationMapper reservationMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional
  public ReservationResponse createReservation(CreateReservationRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    Customer customer =
        customerRepository
            .findByIdAndCompanyIdAndDeletedAtIsNull(request.customerId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    Set<UUID> requestedProductIds =
        request.items().stream().map(CreateReservationItemRequest::productId).collect(Collectors.toSet());
    List<Product> products =
        productRepository.findAllByIdInAndCompanyIdAndDeletedAtIsNull(
            requestedProductIds, companyId);
    Map<UUID, Product> productsById =
        products.stream().collect(Collectors.toMap(Product::getId, Function.identity()));

    if (productsById.size() != requestedProductIds.size()) {
      throw new ResourceNotFoundException("Product not found");
    }

    BigDecimal agreedTotal = request.totalAmount().setScale(2, RoundingMode.HALF_UP);
    if (agreedTotal.compareTo(ZERO) <= 0) {
      throw new BadRequestException("Agreed total amount must be greater than zero");
    }

    Reservation reservation = new Reservation();
    reservation.setCompanyId(companyId);
    reservation.setCustomerId(customer.getId());
    reservation.setReservationDate(
        request.reservationDate() != null ? request.reservationDate() : Instant.now(clock));
    reservation.setExpectedDeliveryDate(request.expectedDeliveryDate());
    reservation.setTotalAmount(agreedTotal);
    reservation.setNotes(trimToNull(request.notes()));
    reservation.setStatus(ReservationStatus.PENDING);
    reservation = reservationRepository.saveAndFlush(reservation);

    List<ReservationItem> items = new ArrayList<>(request.items().size());
    for (CreateReservationItemRequest itemReq : request.items()) {
      Product product = productsById.get(itemReq.productId());
      ReservationItem item = new ReservationItem();
      item.setCompanyId(companyId);
      item.setReservationId(reservation.getId());
      item.setProductId(product.getId());
      item.setProductName(product.getName());
      item.setQuantity(itemReq.quantity());
      item.setUnitPrice(product.getPrice().setScale(2, RoundingMode.HALF_UP));
      items.add(item);
    }
    items = reservationItemRepository.saveAll(items);

    inventoryService.allocateStockForReservation(
        companyId, reservation.getId(), aggregateQuantities(items));

    ReservationFinancialSummary summary =
        calculationService.calculate(reservation.getStatus(), reservation.getTotalAmount(), ZERO, 0);
    return reservationMapper.toResponse(reservation, customer, items, List.of(), summary);
  }

  @Transactional(readOnly = true)
  public List<ReservationResponse> listReservations(UUID customerId, ReservationStatus status) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<Reservation> reservations;
    if (customerId != null && status != null) {
      reservations =
          reservationRepository
              .findAllByCompanyIdAndCustomerIdAndStatusOrderByReservationDateDescCreatedAtDesc(
                  companyId, customerId, status);
    } else if (customerId != null) {
      reservations =
          reservationRepository
              .findAllByCompanyIdAndCustomerIdOrderByReservationDateDescCreatedAtDesc(
                  companyId, customerId);
    } else if (status != null) {
      reservations =
          reservationRepository.findAllByCompanyIdAndStatusOrderByReservationDateDescCreatedAtDesc(
              companyId, status);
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
    Map<UUID, List<ReservationPayment>> paymentsByReservationId =
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdInOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservationIds)
            .stream()
            .collect(Collectors.groupingBy(ReservationPayment::getReservationId));

    return reservations.stream()
        .map(
            reservation -> {
              List<ReservationItem> items =
                  itemsByReservationId.getOrDefault(reservation.getId(), List.of());
              List<ReservationPayment> payments =
                  paymentsByReservationId.getOrDefault(reservation.getId(), List.of());
              ReservationFinancialSummary summary = summarizePayments(reservation, payments);
              return reservationMapper.toResponse(
                  reservation,
                  customersById.get(reservation.getCustomerId()),
                  items,
                  payments,
                  summary);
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
    List<ReservationResponse> all = listReservations(null, null);
    long totalCount = all.size();
    long activeCount = 0;
    long pendingCount = 0;
    long partiallyPaidCount = 0;
    long fullyPaidCount = 0;
    long deliveredCount = 0;
    long cancelledCount = 0;
    BigDecimal totalAgreed = ZERO;
    BigDecimal totalReceived = ZERO;
    BigDecimal totalOutstanding = ZERO;

    for (ReservationResponse r : all) {
      switch (r.status()) {
        case PENDING -> pendingCount++;
        case PARTIALLY_PAID -> partiallyPaidCount++;
        case FULLY_PAID -> fullyPaidCount++;
        case DELIVERED -> deliveredCount++;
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
        partiallyPaidCount,
        fullyPaidCount,
        deliveredCount,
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

    if (reservation.getStatus() == ReservationStatus.CANCELLED
        || reservation.getStatus() == ReservationStatus.DELIVERED) {
      throw new ConflictException(
          "Delivered or cancelled reservations cannot be edited");
    }

    BigDecimal confirmedPaid =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservationId)
            .setScale(2, RoundingMode.HALF_UP);

    if (request.totalAmount() != null) {
      BigDecimal nextTotal = request.totalAmount().setScale(2, RoundingMode.HALF_UP);
      if (nextTotal.compareTo(confirmedPaid) < 0) {
        throw new ConflictException(
            "Agreed total amount cannot be lower than already confirmed payments ("
                + confirmedPaid
                + ")");
      }
      reservation.setTotalAmount(nextTotal);
    }

    reservation.setExpectedDeliveryDate(request.expectedDeliveryDate());
    reservation.setNotes(trimToNull(request.notes()));

    int confirmedCount = countConfirmedPayments(companyId, reservationId);
    ReservationFinancialSummary summary =
        calculationService.calculate(
            reservation.getStatus(), reservation.getTotalAmount(), confirmedPaid, confirmedCount);
    reservation.setStatus(summary.derivedStatus());
    reservation = reservationRepository.save(reservation);

    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional
  public ReservationPaymentResponse registerPayment(
      UUID reservationId, CreateReservationPaymentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus() == ReservationStatus.CANCELLED) {
      throw new ConflictException("Cannot register payment for a cancelled reservation");
    }
    if (reservation.getStatus() == ReservationStatus.DELIVERED) {
      throw new ConflictException("Cannot register payment for an already delivered reservation");
    }

    BigDecimal confirmedPaid =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservationId)
            .setScale(2, RoundingMode.HALF_UP);
    BigDecimal outstanding =
        reservation.getTotalAmount().subtract(confirmedPaid).setScale(2, RoundingMode.HALF_UP);

    if (outstanding.compareTo(ZERO) <= 0) {
      throw new ConflictException("Reservation is already fully paid");
    }

    BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
    if (amount.compareTo(outstanding) > 0) {
      throw new ConflictException(
          "Payment amount exceeds the reservation outstanding balance of " + outstanding);
    }

    ReservationPayment payment = new ReservationPayment();
    payment.setCompanyId(companyId);
    payment.setReservationId(reservationId);
    payment.setAmount(amount);
    payment.setPaymentMethod(request.paymentMethod());
    payment.setPaymentDate(
        request.paymentDate() != null ? request.paymentDate() : Instant.now(clock));
    payment.setStatus(PaymentStatus.CONFIRMED);
    payment.setTransactionReference(trimToNull(request.transactionReference()));
    payment.setNotes(trimToNull(request.notes()));
    payment = reservationPaymentRepository.save(payment);

    BigDecimal newPaidTotal = confirmedPaid.add(amount).setScale(2, RoundingMode.HALF_UP);
    ReservationFinancialSummary summary =
        calculationService.calculate(
            reservation.getStatus(), reservation.getTotalAmount(), newPaidTotal, 1);
    reservation.setStatus(summary.derivedStatus());
    reservationRepository.save(reservation);

    return reservationMapper.toPaymentResponse(payment);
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
  public ReservationResponse markAsDelivered(UUID reservationId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus() == ReservationStatus.CANCELLED) {
      throw new ConflictException("Cannot deliver a cancelled reservation");
    }
    if (reservation.getStatus() == ReservationStatus.DELIVERED) {
      throw new ConflictException("Reservation is already marked as delivered");
    }

    BigDecimal confirmedPaid =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservationId)
            .setScale(2, RoundingMode.HALF_UP);
    if (confirmedPaid.compareTo(reservation.getTotalAmount()) < 0) {
      throw new ConflictException(
          "Reservation must be fully paid before marking as delivered");
    }

    reservation.setStatus(ReservationStatus.DELIVERED);
    reservation.setDeliveredAt(Instant.now(clock));
    reservation = reservationRepository.save(reservation);

    return loadEnrichedResponse(companyId, reservation);
  }

  @Transactional
  public ReservationResponse cancelReservation(UUID reservationId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus() == ReservationStatus.CANCELLED) {
      throw new ConflictException("Reservation is already cancelled");
    }
    if (reservation.getStatus() == ReservationStatus.DELIVERED) {
      throw new ConflictException("Delivered reservations cannot be cancelled");
    }
    if (reservationPaymentRepository.existsByCompanyIdAndReservationIdAndStatus(
        companyId, reservationId, PaymentStatus.CONFIRMED)) {
      throw new ConflictException(
          "Cannot cancel a reservation with confirmed payments; cancel or refund payments first");
    }

    List<ReservationItem> items =
        reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
            companyId, reservationId);
    inventoryService.releaseStockForReservation(
        companyId, reservationId, aggregateQuantities(items));

    reservation.setStatus(ReservationStatus.CANCELLED);
    reservation.setCancelledAt(Instant.now(clock));
    reservation = reservationRepository.save(reservation);

    return loadEnrichedResponse(companyId, reservation);
  }

  private ReservationPaymentResponse transitionPaymentStatus(
      UUID reservationId,
      UUID paymentId,
      PaymentStatus targetStatus,
      PaymentActionRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Reservation reservation =
        reservationRepository
            .findByIdAndCompanyIdForUpdate(reservationId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

    if (reservation.getStatus() == ReservationStatus.DELIVERED) {
      throw new ConflictException("Cannot modify payments for a delivered reservation");
    }
    if (reservation.getStatus() == ReservationStatus.CANCELLED) {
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
    if (request != null && StringUtils.hasText(request.notes())) {
      String note = request.notes().trim();
      payment.setNotes(
          StringUtils.hasText(payment.getNotes()) ? payment.getNotes() + "\n" + note : note);
    }
    payment = reservationPaymentRepository.saveAndFlush(payment);

    BigDecimal confirmedPaid =
        reservationPaymentRepository
            .sumConfirmedAmountByCompanyIdAndReservationId(companyId, reservationId)
            .setScale(2, RoundingMode.HALF_UP);
    int confirmedCount = countConfirmedPayments(companyId, reservationId);
    ReservationFinancialSummary summary =
        calculationService.calculate(
            reservation.getStatus(), reservation.getTotalAmount(), confirmedPaid, confirmedCount);
    reservation.setStatus(summary.derivedStatus());
    reservationRepository.save(reservation);

    return reservationMapper.toPaymentResponse(payment);
  }

  private ReservationResponse loadEnrichedResponse(UUID companyId, Reservation reservation) {
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(reservation.getCustomerId(), companyId)
            .orElse(null);
    List<ReservationItem> items =
        reservationItemRepository.findAllByCompanyIdAndReservationIdOrderByIdAsc(
            companyId, reservation.getId());
    List<ReservationPayment> payments =
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservation.getId());
    ReservationFinancialSummary summary = summarizePayments(reservation, payments);
    return reservationMapper.toResponse(reservation, customer, items, payments, summary);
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

  private int countConfirmedPayments(UUID companyId, UUID reservationId) {
    return (int)
        reservationPaymentRepository
            .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                companyId, reservationId)
            .stream()
            .filter(p -> p.getStatus() == PaymentStatus.CONFIRMED)
            .count();
  }

  private static Map<UUID, Integer> aggregateQuantities(List<ReservationItem> items) {
    Map<UUID, Integer> quantities = new LinkedHashMap<>();
    for (ReservationItem item : items) {
      quantities.merge(item.getProductId(), item.getQuantity(), Integer::sum);
    }
    return quantities;
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
