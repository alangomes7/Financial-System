package br.com.financial.sale;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record WriteOffResponse(
    UUID id,
    UUID receivableId,
    String amount,
    boolean isWriteOff,
    LocalDate writtenOffAt,
    String reason,
    UUID actorId,
    Instant createdAt) {}
