package br.com.financial.reminder.entity;

import br.com.financial.notification.entity.NotificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "reminder_deliveries")
public class ReminderDelivery {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "reminder_id", nullable = false, updatable = false)
  private UUID reminderId;

  @Column(name = "attempt_number", nullable = false, updatable = false)
  private Integer attemptNumber;

  @Column(name = "provider_name", nullable = false, updatable = false, length = 50)
  private String providerName;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private NotificationStatus status;

  @Column(name = "external_message_id", length = 150)
  private String externalMessageId;

  @Column(name = "provider_response", columnDefinition = "TEXT")
  private String providerResponse;

  @Column(name = "error_message", columnDefinition = "TEXT")
  private String errorMessage;

  @Column(name = "retryable", nullable = false, updatable = false)
  private boolean retryable;

  @Column(name = "attempted_at", nullable = false, updatable = false)
  private Instant attemptedAt;

  @Column(name = "delivered_at")
  private Instant deliveredAt;

  @Column(name = "read_at")
  private Instant readAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.attemptedAt == null) {
      this.attemptedAt = now;
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
  }
}
