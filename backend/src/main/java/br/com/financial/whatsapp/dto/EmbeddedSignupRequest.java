package br.com.financial.whatsapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmbeddedSignupRequest(
    @NotBlank @Size(max = 2048) String code,
    @NotBlank @Size(max = 128) String businessAccountId,
    @NotBlank @Size(max = 128) String phoneNumberId,
    @Size(max = 40) String displayPhoneNumber,
    @Size(max = 500) String redirectUri) {}
