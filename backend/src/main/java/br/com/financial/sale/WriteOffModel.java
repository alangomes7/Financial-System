package br.com.financial.sale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "write_offs")
public class WriteOffModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "receivable_id")
  private AccountReceivableModel receivable;

  @Column(name = "payable_id")
  private UUID payableId;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @Column(name = "is_write_off", nullable = false)
  private boolean writeOff = true;

  @Column(name = "written_off_at", nullable = false)
  private LocalDate writtenOffAt;

  @Column(nullable = false, length = 500)
  private String reason;

  @Column(name = "actor_id", nullable = false)
  private UUID actorId;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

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

  public AccountReceivableModel getReceivable() {
    return receivable;
  }

  public void setReceivable(AccountReceivableModel receivable) {
    this.receivable = receivable;
  }

  public UUID getPayableId() {
    return payableId;
  }

  public void setPayableId(UUID payableId) {
    this.payableId = payableId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public void setAmount(BigDecimal amount) {
    this.amount = amount;
  }

  public boolean isWriteOff() {
    return writeOff;
  }

  public void setWriteOff(boolean writeOff) {
    this.writeOff = writeOff;
  }

  public LocalDate getWrittenOffAt() {
    return writtenOffAt;
  }

  public void setWrittenOffAt(LocalDate writtenOffAt) {
    this.writtenOffAt = writtenOffAt;
  }

  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = reason;
  }

  public UUID getActorId() {
    return actorId;
  }

  public void setActorId(UUID actorId) {
    this.actorId = actorId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
