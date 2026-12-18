package br.com.financial.sale.dto;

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

public record CreateSaleRequest(
    @NotNull(message = "Customer ID is required") UUID customerId,
    Instant saleDate,
    @DecimalMin(value = "0.00", message = "Discount amount cannot be negative")
        @Digits(
            integer = 10,
            fraction = 2,
            message = "Discount amount must have at most 2 decimal places")
        BigDecimal discountAmount,
    @Size(max = 2000) String notes,
    @NotEmpty(message = "At least one sale item is required")
        List<@Valid CreateSaleItemRequest> items,
    @NotNull(message = "Installment count is required")
        @Min(value = 1, message = "Installment count must be at least 1")
        @Max(value = 120, message = "Installment count cannot exceed 120")
        Integer installmentCount,
    @NotNull(message = "First due date is required") LocalDate firstDueDate,
    @Min(value = 1, message = "Installment interval days must be at least 1")
        Integer installmentIntervalDays,
    boolean confirm,
    @Min(value = 1, message = "Payment day must be between 1 and 28")
        @Max(value = 28, message = "Payment day must be between 1 and 28")
        Integer paymentDay) {

  public CreateSaleRequest(
      UUID customerId,
      Instant saleDate,
      BigDecimal discountAmount,
      String notes,
      List<CreateSaleItemRequest> items,
      Integer installmentCount,
      LocalDate firstDueDate,
      Integer installmentIntervalDays,
      boolean confirm) {
    this(
        customerId,
        saleDate,
        discountAmount,
        notes,
        items,
        installmentCount,
        firstDueDate,
        installmentIntervalDays,
        confirm,
        null);
  }
}
