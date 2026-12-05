package br.com.financial.whatsapp.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record WhatsAppTestMessageRequest(
    @NotNull UUID customerId,
    @Size(max = 1024) String text,
    @Size(max = 255) String templateName,
    @Size(max = 20) String templateLanguage,
    List<@Size(max = 1024) String> templateParameters,
    @Size(max = 100) String idempotencyKey) {}
