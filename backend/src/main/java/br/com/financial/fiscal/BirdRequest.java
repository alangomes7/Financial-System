package br.com.financial.fiscal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import java.time.LocalDate;

public record BirdRequest(
    @NotBlank String commonName,
    @NotBlank String scientificName,
    @NotBlank String species,
    @NotBlank String bandNumber,
    @NotBlank String bandType,
    @NotNull BirdSex sex,
    @PastOrPresent LocalDate birthDate,
    String environmentalRegistration,
    String breederRegistration) {}
