package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppMessagePurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record WhatsAppTextMessageRequest(
    @NotNull UUID customerId,
    UUID saleId,
    WhatsAppMessagePurpose purpose,
    @Size(max = 4096) String text,
    @Size(max = 255) String templateName,
    @Size(max = 20) String templateLanguage,
    List<@Size(max = 1024) String> templateParameters,
    @NotBlank @Size(max = 100) String idempotencyKey) {}
