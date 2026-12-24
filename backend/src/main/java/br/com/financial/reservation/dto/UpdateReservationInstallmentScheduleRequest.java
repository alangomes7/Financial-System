package br.com.financial.reservation.dto;

import br.com.financial.reservation.entity.InstallmentConfigurationMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;

public record UpdateReservationInstallmentScheduleRequest(
    InstallmentConfigurationMode mode,
    @Min(value = 1, message = "Installment count must be at least 1")
        @Max(value = 120, message = "Installment count cannot exceed 120")
        Integer installmentCount,
    LocalDate firstDueDate,
    @Min(value = 1, message = "Installment interval days must be at least 1")
        @Max(value = 365, message = "Installment interval days cannot exceed 365")
        Integer installmentIntervalDays,
    @Min(value = 1, message = "Payment day must be between 1 and 28")
        @Max(value = 28, message = "Payment day must be between 1 and 28")
        Integer paymentDay,
    @Valid List<ReservationInstallmentInputRequest> installments) {}
