package br.com.financial.supplier;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
    @NotBlank(message = "Legal name is required")
        @Size(max = 255, message = "Legal name must not exceed 255 characters")
        String legalName,
    @Size(max = 255, message = "Trade name must not exceed 255 characters") String tradeName,
    @ValidSupplierTaxDocument
        @Size(max = 18, message = "Tax document must not exceed 18 characters")
        String taxDocument,
    @Size(max = 150, message = "Contact name must not exceed 150 characters") String contactName,
    @Email(message = "Email must be valid")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,
    @Size(max = 50, message = "Phone must not exceed 50 characters") String phone,
    @Pattern(
            regexp = "^(?:\\d{5}-?\\d{3})?$",
            message = "Postal code must use the XXXXX-XXX format")
        @Size(max = 9, message = "Postal code must not exceed 9 characters")
        String cep,
    @Size(max = 255, message = "Street must not exceed 255 characters") String street,
    @Size(max = 30, message = "Address number must not exceed 30 characters") String addressNumber,
    @Size(max = 255, message = "Address complement must not exceed 255 characters")
        String complement,
    @Size(max = 120, message = "Neighborhood must not exceed 120 characters") String neighborhood,
    @Size(max = 120, message = "City must not exceed 120 characters") String city,
    @Pattern(
            regexp =
                "^(?:|(?i:AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO))$",
            message = "State must be a valid Brazilian state abbreviation")
        @Size(max = 2, message = "State must not exceed 2 characters")
        String state,
    @Size(max = 120, message = "Bank name must not exceed 120 characters") String bankName,
    @Size(max = 30, message = "Bank branch must not exceed 30 characters") String bankBranch,
    @Size(max = 50, message = "Bank account must not exceed 50 characters") String bankAccount,
    @Size(max = 255, message = "PIX key must not exceed 255 characters") String pixKey,
    @Pattern(
            regexp = "^(?:|PIX|BANK_TRANSFER|BOLETO|CASH|OTHER)$",
            message = "Preferred payment method is not supported")
        String preferredPaymentMethod,
    @Min(value = 0, message = "Payment term days must be zero or greater")
        @Max(value = 365, message = "Payment term days must not exceed 365")
        Integer defaultPaymentTermDays,
    @Size(max = 1000, message = "Notes must not exceed 1000 characters") String notes) {}
