package br.com.financial.reservation.mapper;

import br.com.financial.customer.entity.Customer;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationItem;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.service.ReservationCalculationService.ReservationFinancialSummary;
import java.util.List;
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

  public ReservationPaymentResponse toPaymentResponse(ReservationPayment payment) {
    return new ReservationPaymentResponse(
        payment.getId(),
        payment.getReservationId(),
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

    return new ReservationResponse(
        reservation.getId(),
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
        payments.stream().map(this::toPaymentResponse).toList());
  }
}
