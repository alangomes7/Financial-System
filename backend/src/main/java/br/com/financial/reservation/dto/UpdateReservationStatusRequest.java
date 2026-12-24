package br.com.financial.reservation.dto;

import br.com.financial.reservation.entity.ReservationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateReservationStatusRequest(
    @NotNull(message = "Target status is required") ReservationStatus status,
    @Size(max = 1000) String reason,
    String password) {}
