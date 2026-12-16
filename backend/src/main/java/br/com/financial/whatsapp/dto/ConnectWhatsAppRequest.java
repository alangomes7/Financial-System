package br.com.financial.whatsapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record ConnectWhatsAppRequest(
    @NotBlank(message = "WABA ID is required") @Size(max = 100) String wabaId,
    @NotBlank(message = "Phone Number ID is required") @Size(max = 100) String phoneNumberId,
    @Size(max = 30) String displayPhoneNumber,
    @NotBlank(message = "Access token is required") @Size(max = 1000) String accessToken,
    Instant tokenExpiresAt) {}
