package br.com.financial.reservation.dto;

import br.com.financial.reservation.entity.ReservationStatus;
import java.time.Instant;
import java.util.UUID;

public record ReservationStatusHistoryResponse(
    UUID id,
    ReservationStatus fromStatus,
    ReservationStatus toStatus,
    String changedBy,
    String reason,
    Instant changedAt) {}
