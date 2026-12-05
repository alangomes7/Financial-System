package br.com.financial.whatsapp.dto;

import java.time.Instant;
import java.util.UUID;

public record WhatsAppCustomerPolicyResponse(
    UUID customerId,
    String customerName,
    String customerPhone,
    String normalizedPhone,
    boolean whatsappEnabled,
    boolean optedOut,
    Instant whatsappConsentAt,
    Instant whatsappOptOutAt,
    Instant lastInboundWhatsappAt,
    boolean withinCustomerServiceWindow,
    Instant serviceWindowExpiresAt) {}
