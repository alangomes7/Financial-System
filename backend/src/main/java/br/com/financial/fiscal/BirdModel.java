package br.com.financial.fiscal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "birds")
public class BirdModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "common_name", nullable = false, length = 150)
  private String commonName;

  @Column(name = "scientific_name", nullable = false, length = 200)
  private String scientificName;

  @Column(nullable = false, length = 150)
  private String species;

  @Column(name = "band_number", nullable = false, length = 80)
  private String bandNumber;

  @Column(name = "band_type", nullable = false, length = 40)
  private String bandType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BirdSex sex;

  @Column(name = "birth_date")
  private LocalDate birthDate;

  @Column(name = "environmental_registration", length = 100)
  private String environmentalRegistration;

  @Column(name = "breeder_registration", length = 100)
  private String breederRegistration;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BirdStatus status = BirdStatus.AVAILABLE;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private Instant updatedAt;

  protected BirdModel() {}

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public String getCommonName() {
    return commonName;
  }

  public void setCommonName(String commonName) {
    this.commonName = commonName;
  }

  public String getScientificName() {
    return scientificName;
  }

  public void setScientificName(String scientificName) {
    this.scientificName = scientificName;
  }

  public String getSpecies() {
    return species;
  }

  public void setSpecies(String species) {
    this.species = species;
  }

  public String getBandNumber() {
    return bandNumber;
  }

  public void setBandNumber(String bandNumber) {
    this.bandNumber = bandNumber;
  }

  public String getBandType() {
    return bandType;
  }

  public void setBandType(String bandType) {
    this.bandType = bandType;
  }

  public BirdSex getSex() {
    return sex;
  }

  public void setSex(BirdSex sex) {
    this.sex = sex;
  }

  public LocalDate getBirthDate() {
    return birthDate;
  }

  public void setBirthDate(LocalDate birthDate) {
    this.birthDate = birthDate;
  }

  public String getEnvironmentalRegistration() {
    return environmentalRegistration;
  }

  public void setEnvironmentalRegistration(String environmentalRegistration) {
    this.environmentalRegistration = environmentalRegistration;
  }

  public String getBreederRegistration() {
    return breederRegistration;
  }

  public void setBreederRegistration(String breederRegistration) {
    this.breederRegistration = breederRegistration;
  }

  public BirdStatus getStatus() {
    return status;
  }

  public void setStatus(BirdStatus status) {
    this.status = status;
  }
}
