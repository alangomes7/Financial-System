package br.com.financial.reservation.mapper;

import br.com.financial.customer.entity.Customer;
import br.com.financial.payment.dto.PaymentAllocationItemResponse;
import br.com.financial.payment.entity.PaymentAllocation;
import br.com.financial.payment.service.PaymentSequenceCalculator;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.ReservationStatusHistoryResponse;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationItem;
import br.com.financial.reservation.entity.ReservationOrigin;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.entity.ReservationStatusHistory;
import br.com.financial.reservation.service.ReservationCalculationService.ReservationFinancialSummary;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ReservationMapper {

  private final br.com.financial.installment.service.FinancialStatusService financialStatusService;
  private final java.time.Clock clock;

  public ReservationMapper(
      br.com.financial.installment.service.FinancialStatusService financialStatusService,
      java.time.Clock clock) {
    this.financialStatusService = financialStatusService;
    this.clock = clock;
  }

  public ReservationItemResponse toItemResponse(ReservationItem item) {
    BigDecimal effectiveFinalUnitPrice =
        item.getFinalUnitPrice() != null ? item.getFinalUnitPrice() : item.getUnitPrice();
    return new ReservationItemResponse(
        item.getId(),
        item.getProductId(),
        item.getProductName(),
        item.getQuantity(),
        item.getUnitPrice(),
        effectiveFinalUnitPrice);
  }

  public ReservationStatusHistoryResponse toStatusHistoryResponse(
      ReservationStatusHistory history) {
    return new ReservationStatusHistoryResponse(
        history.getId(),
        history.getFromStatus(),
        history.getToStatus(),
        history.getChangedBy(),
        history.getReason(),
        history.getChangedAt());
  }

  public ReservationInstallmentResponse toInstallmentResponse(
      ReservationInstallment installment,
      Integer reservationNumber,
      int totalInstallments,
      BigDecimal paidAmount) {
    java.time.LocalDate today = java.time.LocalDate.now(clock);
    var statusSummary =
        financialStatusService.calculateInstallmentStatus(
            installment.getAmount(), paidAmount, installment.getDueDate(), today);
    BigDecimal total = installment.getAmount().setScale(2, RoundingMode.HALF_UP);
    BigDecimal originalAmount =
        installment.getOriginalAmount() != null
            ? installment.getOriginalAmount().setScale(2, RoundingMode.HALF_UP)
            : total;
    return new ReservationInstallmentResponse(
        installment.getId(),
        installment.getReservationId(),
        reservationNumber,
        installment.getInstallmentNumber(),
        totalInstallments > 0 ? totalInstallments : null,
        total,
        originalAmount,
        statusSummary.paidAmount(),
        statusSummary.outstandingBalance(),
        statusSummary.status(),
        installment.getDueDate(),
        installment.isManualAmount(),
        installment.getDescription(),
        installment.getCreatedAt(),
        installment.getUpdatedAt());
  }

  public ReservationPaymentResponse toPaymentResponse(ReservationPayment payment) {
    return toPaymentResponse(payment, null, null, null);
  }

  public ReservationPaymentResponse toPaymentResponse(
      ReservationPayment payment,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments) {
    return toPaymentResponse(
        payment, reservationNumber, installmentNumber, totalInstallments, null, null);
  }

  public ReservationPaymentResponse toPaymentResponse(
      ReservationPayment payment,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments) {
    return toPaymentResponse(
        payment,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        null,
        null);
  }

  public ReservationPaymentResponse toPaymentResponse(
      ReservationPayment payment,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments,
      ReservationStatus reservationStatus,
      ReservationOrigin reservationOrigin) {
    return toPaymentResponse(
        payment,
        reservationNumber,
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        reservationStatus,
        reservationOrigin,
        List.of());
  }

  public ReservationPaymentResponse toPaymentResponse(
      ReservationPayment payment,
      Integer reservationNumber,
      Integer installmentNumber,
      Integer totalInstallments,
      Integer paymentNumber,
      Integer expectedPayments,
      ReservationStatus reservationStatus,
      ReservationOrigin reservationOrigin,
      List<PaymentAllocationItemResponse> allocations) {
    return new ReservationPaymentResponse(
        payment.getId(),
        payment.getReservationId(),
        reservationNumber,
        payment.getReservationInstallmentId(),
        installmentNumber,
        totalInstallments,
        paymentNumber,
        expectedPayments,
        payment.getAmount(),
        payment.getPaymentMethod(),
        payment.getPaymentDate(),
        payment.getStatus(),
        payment.getTransactionReference(),
        payment.getNotes(),
        payment.getCreatedAt(),
        reservationStatus,
        reservationOrigin,
        payment.getAllocationStrategy(),
        payment.getRemainingBalanceStrategy(),
        allocations != null ? allocations : List.of(),
        payment.isDownPayment());
  }

  public ReservationResponse toResponse(
      Reservation reservation,
      Customer customer,
      List<ReservationItem> items,
      List<ReservationInstallment> installments,
      Map<UUID, BigDecimal> paidByInstallmentId,
      List<ReservationPayment> payments,
      ReservationFinancialSummary summary) {
    return toResponse(
        reservation, customer, items, installments, paidByInstallmentId, payments, summary, List.of());
  }

  public ReservationResponse toResponse(
      Reservation reservation,
      Customer customer,
      List<ReservationItem> items,
      List<ReservationInstallment> installments,
      Map<UUID, BigDecimal> paidByInstallmentId,
      List<ReservationPayment> payments,
      ReservationFinancialSummary summary,
      List<ReservationStatusHistory> statusHistory) {
    return toResponse(
        reservation,
        customer,
        items,
        installments,
        paidByInstallmentId,
        payments,
        Map.of(),
        summary,
        statusHistory);
  }

  public ReservationResponse toResponse(
      Reservation reservation,
      Customer customer,
      List<ReservationItem> items,
      List<ReservationInstallment> installments,
      Map<UUID, BigDecimal> paidByInstallmentId,
      List<ReservationPayment> payments,
      Map<UUID, List<PaymentAllocation>> allocationsByPaymentId,
      ReservationFinancialSummary summary,
      List<ReservationStatusHistory> statusHistory) {
    String customerName = customer != null ? customer.getName() : "";
    String customerCpf = customer != null ? customer.getCpf() : null;
    String customerPhoto = null;
    if (customer != null) {
      customerPhoto =
          StringUtils.hasText(customer.getPhotoStorageKey())
              ? "/api/customers/" + customer.getId() + "/photo"
              : customer.getPhoto();
    }

    int totalInstallments = installments == null ? 0 : installments.size();
    Map<UUID, Integer> installmentNumberById = new HashMap<>();
    if (installments != null) {
      for (ReservationInstallment ri : installments) {
        installmentNumberById.put(ri.getId(), ri.getInstallmentNumber());
      }
    }

    List<ReservationInstallmentResponse> installmentResponses =
        installments == null
            ? List.of()
            : installments.stream()
                .map(
                    ri ->
                        toInstallmentResponse(
                            ri,
                            reservation.getReservationNumber(),
                            totalInstallments,
                            paidByInstallmentId != null
                                ? paidByInstallmentId.getOrDefault(ri.getId(), BigDecimal.ZERO)
                                : BigDecimal.ZERO))
                .toList();

    Map<UUID, PaymentPosition> paymentPositions =
        PaymentSequenceCalculator.computeForReservation(
            reservation, installments, payments, paidByInstallmentId);

    List<ReservationPaymentResponse> paymentResponses =
        payments.stream()
            .map(
                p -> {
                  Integer instNum =
                      p.getReservationInstallmentId() != null
                          ? installmentNumberById.get(p.getReservationInstallmentId())
                          : null;
                  PaymentPosition pos = paymentPositions.get(p.getId());
                  List<PaymentAllocationItemResponse> allocResponses =
                      allocationsByPaymentId == null
                          ? List.of()
                          : allocationsByPaymentId.getOrDefault(p.getId(), List.of()).stream()
                              .map(
                                  a ->
                                      new PaymentAllocationItemResponse(
                                          a.getInstallmentId(),
                                          installmentNumberById.get(a.getInstallmentId()),
                                          a.getAllocatedAmount(),
                                          a.getAllocationOrder()))
                              .toList();
                  return toPaymentResponse(
                      p,
                      reservation.getReservationNumber(),
                      instNum,
                      instNum != null && totalInstallments > 0 ? totalInstallments : null,
                      pos != null ? pos.paymentNumber() : null,
                      pos != null ? pos.expectedPayments() : null,
                      reservation.getStatus(),
                      reservation.getOrigin(),
                      allocResponses);
                })
            .toList();

    List<ReservationStatusHistoryResponse> historyResponses =
        statusHistory == null
            ? List.of()
            : statusHistory.stream().map(this::toStatusHistoryResponse).toList();

    return new ReservationResponse(
        reservation.getId(),
        reservation.getReservationNumber(),
        reservation.getLegacySaleNumber(),
        reservation.getCustomerId(),
        customerName,
        customerCpf,
        customerPhoto,
        reservation.getReservationDate(),
        reservation.getExpectedDeliveryDate(),
        summary.totalAmount(),
        reservation.getDiscountAmount() != null ? reservation.getDiscountAmount() : BigDecimal.ZERO,
        reservation.getPaymentDay(),
        summary.paidAmount(),
        summary.outstandingBalance(),
        summary.completionPercentage(),
        summary.confirmedPaymentsCount(),
        reservation.getStatus(),
        reservation.getOrigin() != null ? reservation.getOrigin() : ReservationOrigin.RESERVATION,
        summary.financialStatus(),
        reservation.getStatus().allowedTransitions(),
        reservation.isStockAllocated(),
        reservation.getNotes(),
        reservation.getConfirmedAt(),
        reservation.getSalleAt(),
        reservation.getCancelledAt(),
        reservation.getCreatedAt(),
        reservation.getUpdatedAt(),
        items.stream().map(this::toItemResponse).toList(),
        installmentResponses,
        paymentResponses,
        historyResponses,
        reservation.getSaleName(),
        reservation.isCustomName(),
        reservation.getInstallmentConfigurationMode() != null
            ? reservation.getInstallmentConfigurationMode()
            : InstallmentConfigurationMode.EQUAL);
  }
}
