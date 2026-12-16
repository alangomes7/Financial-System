package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import java.time.Instant;
import java.util.UUID;

public record WhatsAppIntegrationResponse(
    UUID id,
    String wabaId,
    String phoneNumberId,
    String displayPhoneNumber,
    WhatsAppIntegrationStatus status,
    boolean tokenConfigured,
    Instant tokenExpiresAt,
    String tokenStatus,
    Instant verifiedAt,
    String lastError,
    Instant createdAt,
    Instant updatedAt) {}
