package br.com.financial.settings.dto;

import java.time.Instant;
import java.util.UUID;

public record CompanySettingsResponse(
    UUID id,
    UUID companyId,
    String timezone,
    boolean hasLogo,
    String logoUrl,
    String brandPrimaryColor,
    String brandSecondaryColor,
    String brandAccentColor,
    Instant createdAt,
    Instant updatedAt) {}
