package br.com.financial.reservation.service;

import br.com.financial.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

@Service
public class ReservationCalculationService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
  private static final BigDecimal HUNDRED = new BigDecimal("100.00");

  public record ReservationFinancialSummary(
      BigDecimal totalAmount,
      BigDecimal paidAmount,
      BigDecimal outstandingBalance,
      BigDecimal completionPercentage,
      int confirmedPaymentsCount,
      ReservationStatus derivedStatus) {}

  public ReservationFinancialSummary calculate(
      ReservationStatus currentStatus,
      BigDecimal agreedTotalAmount,
      BigDecimal confirmedPaidAmount,
      int confirmedPaymentsCount) {
    BigDecimal total = normalizeMoney(agreedTotalAmount);
    BigDecimal paid = normalizeMoney(confirmedPaidAmount);
    BigDecimal outstanding = total.subtract(paid).max(ZERO).setScale(2, RoundingMode.HALF_UP);

    BigDecimal percentage;
    if (total.compareTo(ZERO) <= 0 || paid.compareTo(ZERO) <= 0) {
      percentage = ZERO;
    } else if (outstanding.compareTo(ZERO) == 0) {
      percentage = HUNDRED;
    } else {
      percentage =
          paid.multiply(HUNDRED)
              .divide(total, 2, RoundingMode.HALF_UP)
              .min(HUNDRED);
    }

    ReservationStatus derivedStatus;
    if (currentStatus == ReservationStatus.CANCELLED) {
      derivedStatus = ReservationStatus.CANCELLED;
    } else if (currentStatus == ReservationStatus.DELIVERED) {
      derivedStatus = ReservationStatus.DELIVERED;
    } else if (paid.compareTo(ZERO) <= 0) {
      derivedStatus = ReservationStatus.PENDING;
    } else if (outstanding.compareTo(ZERO) == 0) {
      derivedStatus = ReservationStatus.FULLY_PAID;
    } else {
      derivedStatus = ReservationStatus.PARTIALLY_PAID;
    }

    return new ReservationFinancialSummary(
        total, paid, outstanding, percentage, confirmedPaymentsCount, derivedStatus);
  }

  private static BigDecimal normalizeMoney(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
  }
}
