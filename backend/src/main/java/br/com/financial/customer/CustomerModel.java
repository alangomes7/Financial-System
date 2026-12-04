package br.com.financial.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "customers")
public class CustomerModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "colaborador", nullable = false, length = 255)
  private String colaborador;

  @Column(name = "numero_contato", nullable = false, length = 30)
  private String numeroContato;

  @Column(name = "cpf", nullable = false, length = 11)
  private String cpf;

  @Column(name = "rg", nullable = false, length = 30)
  private String rg;

  @Column(name = "email_google_drive", nullable = false, length = 255)
  private String emailGoogleDrive;

  @Column(name = "cep", nullable = false, length = 9)
  private String cep;

  @Column(name = "rua", nullable = false, length = 255)
  private String rua;

  @Column(name = "numero_endereco", nullable = false, length = 30)
  private String numeroEndereco;

  @Column(name = "complemento", length = 255)
  private String complemento;

  @Column(name = "bairro", nullable = false, length = 120)
  private String bairro;

  @Column(name = "cidade", nullable = false, length = 120)
  private String cidade;

  @Column(name = "uf", nullable = false, length = 2)
  private String uf;

  @Column(name = "ctf", length = 50)
  private String ctf;

  @Column(name = "criatorio")
  private UUID criatorio;

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  public CustomerModel() {}

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public String getColaborador() {
    return colaborador;
  }

  public void setColaborador(String colaborador) {
    this.colaborador = colaborador;
  }

  public String getNumeroContato() {
    return numeroContato;
  }

  public void setNumeroContato(String numeroContato) {
    this.numeroContato = numeroContato;
  }

  public String getCpf() {
    return cpf;
  }

  public void setCpf(String cpf) {
    this.cpf = cpf;
  }

  public String getRg() {
    return rg;
  }

  public void setRg(String rg) {
    this.rg = rg;
  }

  public String getEmailGoogleDrive() {
    return emailGoogleDrive;
  }

  public void setEmailGoogleDrive(String emailGoogleDrive) {
    this.emailGoogleDrive = emailGoogleDrive;
  }

  public String getCep() {
    return cep;
  }

  public void setCep(String cep) {
    this.cep = cep;
  }

  public String getRua() {
    return rua;
  }

  public void setRua(String rua) {
    this.rua = rua;
  }

  public String getNumeroEndereco() {
    return numeroEndereco;
  }

  public void setNumeroEndereco(String numeroEndereco) {
    this.numeroEndereco = numeroEndereco;
  }

  public String getComplemento() {
    return complemento;
  }

  public void setComplemento(String complemento) {
    this.complemento = complemento;
  }

  public String getBairro() {
    return bairro;
  }

  public void setBairro(String bairro) {
    this.bairro = bairro;
  }

  public String getCidade() {
    return cidade;
  }

  public void setCidade(String cidade) {
    this.cidade = cidade;
  }

  public String getUf() {
    return uf;
  }

  public void setUf(String uf) {
    this.uf = uf;
  }

  public String getCtf() {
    return ctf;
  }

  public void setCtf(String ctf) {
    this.ctf = ctf;
  }

  public UUID getCriatorio() {
    return criatorio;
  }

  public void setCriatorio(UUID criatorio) {
    this.criatorio = criatorio;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }
}
