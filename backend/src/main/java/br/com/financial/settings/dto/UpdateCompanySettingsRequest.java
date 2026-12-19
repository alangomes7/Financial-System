package br.com.financial.settings.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateCompanySettingsRequest(
    @NotBlank(message = "Timezone is required") @Size(max = 64) String timezone) {}
