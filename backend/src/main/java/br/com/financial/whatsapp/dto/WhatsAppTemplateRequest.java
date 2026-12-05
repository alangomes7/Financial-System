package br.com.financial.whatsapp.dto;

import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WhatsAppTemplateRequest(
    @NotBlank @Size(max = 255) String templateName,
    @NotBlank @Size(max = 20) String languageCode,
    @NotBlank @Size(max = 30) String category,
    WhatsAppTemplateStatus status,
    @Size(max = 2000) String bodyPreview,
    @Min(0) Integer parameterCount) {}
