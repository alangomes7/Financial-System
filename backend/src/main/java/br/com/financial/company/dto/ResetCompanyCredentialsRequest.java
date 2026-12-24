package br.com.financial.company.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetCompanyCredentialsRequest(
    @NotBlank(message = "Account email is required")
        @Email(message = "Account email must be valid")
        @Size(max = 150, message = "Account email must be at most 150 characters")
        String accountEmail,
    @Size(min = 8, max = 100, message = "Account password must be between 8 and 100 characters")
        String accountPassword) {

  public ResetCompanyCredentialsRequest {
    if (accountEmail != null) {
      accountEmail = accountEmail.trim();
    }
  }
}
