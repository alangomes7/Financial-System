package br.com.financial.company.dto;

import br.com.financial.common.validation.ValidTaxIdentifier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateCompanyRequest(
    @NotBlank(message = "Tax identifier is required") @ValidTaxIdentifier String taxIdentifier,
    @NotBlank(message = "Company name is required") @Size(max = 150) String name,
    @NotBlank(message = "Company email is required")
        @Email(message = "Invalid company email")
        @Size(max = 150)
        String email,
    @Size(max = 20) String phone,
    @Valid CompanyAddressDto address) {}
