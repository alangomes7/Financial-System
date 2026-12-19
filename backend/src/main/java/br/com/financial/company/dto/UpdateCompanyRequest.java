package br.com.financial.company.dto;

import br.com.financial.common.validation.ValidCnpj;
import br.com.financial.common.validation.ValidCpf;
import br.com.financial.common.validation.ValidCtfNumber;
import br.com.financial.common.validation.ValidPhone;
import br.com.financial.common.validation.ValidTaxIdentifier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateCompanyRequest(
    @ValidTaxIdentifier String taxIdentifier,
    @ValidCnpj String cnpj,
    @ValidCpf String cpf,
    @Size(max = 30) @ValidCtfNumber String ctfNumber,
    @NotBlank(message = "Company name is required") @Size(max = 150) String name,
    @NotBlank(message = "Company email is required")
        @Email(message = "Invalid company email")
        @Size(max = 150)
        String email,
    @Size(max = 20) @ValidPhone String phone,
    @Valid CompanyAddressDto address) {

  public UpdateCompanyRequest(
      String taxIdentifier,
      String name,
      String email,
      String phone,
      CompanyAddressDto address) {
    this(taxIdentifier, null, null, null, name, email, phone, address);
  }
}
