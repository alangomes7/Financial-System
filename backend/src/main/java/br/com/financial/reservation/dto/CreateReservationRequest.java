package br.com.financial.reservation.dto;

import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import br.com.financial.reservation.entity.ReservationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateReservationRequest(
    @NotNull(message = "Customer ID is required") UUID customerId,
    @NotEmpty(message = "Reservation must contain at least one product")
        @Valid
        List<CreateReservationItemRequest> items,
    Instant reservationDate,
    LocalDate expectedDeliveryDate,
    @NotNull(message = "Agreed total amount is required")
        @DecimalMin(value = "0.00", message = "Total amount cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal totalAmount,
    @DecimalMin(value = "0.00", message = "Discount amount cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal discountAmount,
    @Size(max = 2000) String notes,
    @Min(value = 1, message = "Installment count must be at least 1")
        @Max(value = 120, message = "Installment count cannot exceed 120")
        Integer installmentCount,
    LocalDate firstDueDate,
    @Min(value = 1, message = "Installment interval days must be at least 1")
        @Max(value = 365, message = "Installment interval days cannot exceed 365")
        Integer installmentIntervalDays,
    @Min(value = 1, message = "Payment day must be between 1 and 31")
        @Max(value = 31, message = "Payment day must be between 1 and 31")
        Integer paymentDay,
    ReservationStatus initialStatus,
    InstallmentConfigurationMode installmentConfigurationMode,
    @Valid List<ReservationInstallmentInputRequest> installments,
    @DecimalMin(value = "0.00", message = "Down payment amount cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal downPaymentAmount,
    PaymentMethod downPaymentMethod,
    Instant downPaymentDate,
    @Size(max = 150) String downPaymentTransactionReference,
    @Size(max = 1000) String downPaymentNotes,
    @Size(max = 64) String clientRequestId) {

  public CreateReservationRequest(
      UUID customerId,
      List<CreateReservationItemRequest> items,
      Instant reservationDate,
      LocalDate expectedDeliveryDate,
      BigDecimal totalAmount,
      BigDecimal discountAmount,
      String notes,
      Integer installmentCount,
      LocalDate firstDueDate,
      Integer installmentIntervalDays,
      Integer paymentDay,
      ReservationStatus initialStatus,
      InstallmentConfigurationMode installmentConfigurationMode,
      List<ReservationInstallmentInputRequest> installments) {
    this(
        customerId,
        items,
        reservationDate,
        expectedDeliveryDate,
        totalAmount,
        discountAmount,
        notes,
        installmentCount,
        firstDueDate,
        installmentIntervalDays,
        paymentDay,
        initialStatus,
        installmentConfigurationMode,
        installments,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  public CreateReservationRequest(
      UUID customerId,
      List<CreateReservationItemRequest> items,
      Instant reservationDate,
      LocalDate expectedDeliveryDate,
      BigDecimal totalAmount,
      BigDecimal discountAmount,
      String notes,
      Integer installmentCount,
      LocalDate firstDueDate,
      Integer installmentIntervalDays,
      Integer paymentDay,
      ReservationStatus initialStatus) {
    this(
        customerId,
        items,
        reservationDate,
        expectedDeliveryDate,
        totalAmount,
        discountAmount,
        notes,
        installmentCount,
        firstDueDate,
        installmentIntervalDays,
        paymentDay,
        initialStatus,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  public CreateReservationRequest(
      UUID customerId,
      List<CreateReservationItemRequest> items,
      Instant reservationDate,
      LocalDate expectedDeliveryDate,
      BigDecimal totalAmount,
      BigDecimal discountAmount,
      String notes,
      Integer installmentCount,
      LocalDate firstDueDate,
      Integer installmentIntervalDays,
      Integer paymentDay) {
    this(
        customerId,
        items,
        reservationDate,
        expectedDeliveryDate,
        totalAmount,
        discountAmount,
        notes,
        installmentCount,
        firstDueDate,
        installmentIntervalDays,
        paymentDay,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  public CreateReservationRequest(
      UUID customerId,
      List<CreateReservationItemRequest> items,
      Instant reservationDate,
      LocalDate expectedDeliveryDate,
      BigDecimal totalAmount,
      String notes) {
    this(
        customerId,
        items,
        reservationDate,
        expectedDeliveryDate,
        totalAmount,
        BigDecimal.ZERO,
        notes,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }
}
