package br.com.financial.negotiation;

import jakarta.validation.constraints.*;

public record AttachmentRequest(
    @NotBlank @Size(max = 255) String fileName,
    @NotBlank @Size(max = 120) String contentType,
    @NotBlank @Size(max = 500) String storageKey) {}
