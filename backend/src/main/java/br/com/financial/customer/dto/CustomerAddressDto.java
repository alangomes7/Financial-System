package br.com.financial.customer.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerAddressDto(
    @Pattern(regexp = "^(\\d{5}-?\\d{3})?$", message = "Postal code must have 8 digits")
        String postalCode,
    @Size(max = 150) String street,
    @Size(max = 20) String number,
    @Size(max = 100) String complement,
    @Size(max = 100) String neighborhood,
    @Size(max = 100) String city,
    @Pattern(regexp = "^([A-Za-z]{2})?$", message = "State must be a 2-letter code") String state) {}
