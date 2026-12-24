package br.com.financial.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateOwnCredentialsRequest(
    @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 150, message = "Email must be at most 150 characters")
        String email,
    @NotBlank(message = "Current password is required") String currentPassword,
    @Size(min = 8, max = 100, message = "New password must be between 8 and 100 characters")
        String newPassword) {

  public UpdateOwnCredentialsRequest {
    if (email != null) {
      email = email.trim();
    }
  }
}
