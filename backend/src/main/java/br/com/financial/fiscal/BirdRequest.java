package br.com.financial.fiscal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record BirdRequest(
    @NotBlank @Size(max = 150) String commonName,
    @NotBlank @Size(max = 200) String scientificName,
    @NotBlank @Size(max = 150) String species,
    @NotBlank @Size(max = 80) String bandNumber,
    @NotBlank @Size(max = 40) String bandType,
    @NotNull BirdSex sex,
    @PastOrPresent LocalDate birthDate,
    @Size(max = 100) String environmentalRegistration,
    @Size(max = 100) String breederRegistration) {}
