package br.com.financial.company;

import java.time.Instant;
import java.util.UUID;

public record AdminCompanyResponse(
    UUID id,
    String legalName,
    String displayName,
    String currency,
    String timezone,
    String contactEmail,
    String contactPhone,
    String contactAddress,
    String loginEmail,
    boolean active,
    Instant createdAt,
    Instant updatedAt,
    Instant deactivatedAt) {}
