package br.com.financial.negotiation;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record InteractionRequest(
    Instant occurredAt,
    @NotBlank @Size(max = 4000) String note,
    @Size(max = 1000) String outcome,
    @Size(max = 255) String responsibleName) {}
