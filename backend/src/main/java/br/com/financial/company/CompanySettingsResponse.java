package br.com.financial.company;

import java.util.UUID;

public record CompanySettingsResponse(
    UUID id,
    String legalName,
    String displayName,
    String currency,
    String timezone,
    String contactEmail,
    String contactPhone,
    String contactAddress) {}
