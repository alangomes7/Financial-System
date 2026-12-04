package br.com.financial.negotiation;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;

public record NegotiationRequest(
    @NotNull UUID customerId,
    UUID receivableId,
    @NotBlank @Size(max = 255) String responsibleName,
    NegotiationStatus status,
    @Size(max = 1000) String outcome,
    LocalDate nextFollowUpDate) {}
