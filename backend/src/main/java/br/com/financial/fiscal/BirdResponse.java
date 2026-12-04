package br.com.financial.fiscal;

import java.time.LocalDate;
import java.util.UUID;

public record BirdResponse(
    UUID id,
    String commonName,
    String scientificName,
    String species,
    String bandNumber,
    String bandType,
    BirdSex sex,
    LocalDate birthDate,
    String environmentalRegistration,
    String breederRegistration,
    BirdStatus status) {
  static BirdResponse from(BirdModel bird) {
    return new BirdResponse(
        bird.getId(),
        bird.getCommonName(),
        bird.getScientificName(),
        bird.getSpecies(),
        bird.getBandNumber(),
        bird.getBandType(),
        bird.getSex(),
        bird.getBirthDate(),
        bird.getEnvironmentalRegistration(),
        bird.getBreederRegistration(),
        bird.getStatus());
  }
}
