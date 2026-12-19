package br.com.financial.reservation.mapper;

import br.com.financial.customer.entity.Customer;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.payment.service.PaymentSequenceCalculator;
import br.com.financial.payment.service.PaymentSequenceCalculator.PaymentPosition;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationItem;
import br.com.financial.reservation.entity.ReservationPayment;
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

  public ReservationItemResponse toItemResponse(ReservationItem item) {
    return new ReservationItemResponse(
        item.getId(),
        item.getProductId(),
        item.getProductName(),
        item.getQuantity(),
        item.getUnitPrice());
  }

  public ReservationInstallmentResponse toInstallmentResponse(
      ReservationInstallment installment,
      Integer reservationNumber,
      int totalInstallments,
      BigDecimal paidAmount) {
    BigDecimal normalizedPaid =
        (paidAmount == null ? BigDecimal.ZERO : paidAmount).setScale(2, RoundingMode.HALF_UP);
    BigDecimal total = installment.getAmount().setScale(2, RoundingMode.HALF_UP);
    BigDecimal outstanding =
        total.subtract(normalizedPaid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    InstallmentStatus status;
    if (outstanding.compareTo(BigDecimal.ZERO) == 0) {
      status = InstallmentStatus.PAID;
    } else if (normalizedPaid.compareTo(BigDecimal.ZERO) > 0) {
      status = InstallmentStatus.PARTIALLY_PAID;
    } else {
      status = InstallmentStatus.PENDING;
    }
    return new ReservationInstallmentResponse(
        installment.getId(),
        installment.getReservationId(),
        reservationNumber,
        installment.getInstallmentNumber(),
        totalInstallments > 0 ? totalInstallments : null,
        total,
        normalizedPaid,
        outstanding,
        status,
        installment.getDueDate(),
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
        payment.getCreatedAt());
  }

  public ReservationResponse toResponse(
      Reservation reservation,
      Customer customer,
      List<ReservationItem> items,
      List<ReservationInstallment> installments,
      Map<UUID, BigDecimal> paidByInstallmentId,
      List<ReservationPayment> payments,
      ReservationFinancialSummary summary) {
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
        PaymentSequenceCalculator.computeForReservation(reservation, installments, payments);

    List<ReservationPaymentResponse> paymentResponses =
        payments.stream()
            .map(
                p -> {
                  Integer instNum =
                      p.getReservationInstallmentId() != null
                          ? installmentNumberById.get(p.getReservationInstallmentId())
                          : null;
                  PaymentPosition pos = paymentPositions.get(p.getId());
                  return toPaymentResponse(
                      p,
                      reservation.getReservationNumber(),
                      instNum,
                      instNum != null && totalInstallments > 0 ? totalInstallments : null,
                      pos != null ? pos.paymentNumber() : null,
                      pos != null ? pos.expectedPayments() : null);
                })
            .toList();

    return new ReservationResponse(
        reservation.getId(),
        reservation.getReservationNumber(),
        reservation.getCustomerId(),
        customerName,
        customerCpf,
        customerPhoto,
        reservation.getReservationDate(),
        reservation.getExpectedDeliveryDate(),
        summary.totalAmount(),
        summary.paidAmount(),
        summary.outstandingBalance(),
        summary.completionPercentage(),
        summary.confirmedPaymentsCount(),
        reservation.getStatus(),
        reservation.getNotes(),
        reservation.getDeliveredAt(),
        reservation.getCancelledAt(),
        reservation.getCreatedAt(),
        reservation.getUpdatedAt(),
        items.stream().map(this::toItemResponse).toList(),
        installmentResponses,
        paymentResponses);
  }
}
