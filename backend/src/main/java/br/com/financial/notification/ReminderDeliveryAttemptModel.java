package br.com.financial.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reminder_delivery_attempts")
public class ReminderDeliveryAttemptModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "reminder_id", nullable = false)
  private ReminderModel reminder;

  @Column(name = "attempted_at", nullable = false)
  private Instant attemptedAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ReminderStatus status;

  @Column(name = "provider_message_id")
  private String providerMessageId;

  @Column(name = "provider_response")
  private String providerResponse;

  @Column(name = "failure_reason")
  private String failureReason;

  @Column(name = "attempt_number", nullable = false)
  private int attemptNumber;

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public Instant getAttemptedAt() {
    return attemptedAt;
  }

  public ReminderStatus getStatus() {
    return status;
  }

  public String getProviderMessageId() {
    return providerMessageId;
  }

  public String getProviderResponse() {
    return providerResponse;
  }

  public String getFailureReason() {
    return failureReason;
  }

  public int getAttemptNumber() {
    return attemptNumber;
  }

  public void setReminder(ReminderModel v) {
    reminder = v;
  }

  public void setAttemptedAt(Instant v) {
    attemptedAt = v;
  }

  public void setStatus(ReminderStatus v) {
    status = v;
  }

  public void setProviderMessageId(String v) {
    providerMessageId = v;
  }

  public void setProviderResponse(String v) {
    providerResponse = v;
  }

  public void setFailureReason(String v) {
    failureReason = v;
  }

  public void setAttemptNumber(int v) {
    attemptNumber = v;
  }
}
