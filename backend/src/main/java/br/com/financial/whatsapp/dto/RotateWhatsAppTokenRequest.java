package br.com.financial.whatsapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record RotateWhatsAppTokenRequest(
    @NotBlank(message = "Access token is required") @Size(max = 1000) String accessToken,
    Instant tokenExpiresAt) {}
