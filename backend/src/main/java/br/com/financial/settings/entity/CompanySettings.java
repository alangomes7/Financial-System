package br.com.financial.settings.entity;

import br.com.financial.notification.entity.NotificationChannel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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
@Table(name = "company_settings")
public class CompanySettings {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "automatic_reminders_enabled", nullable = false)
  private boolean automaticRemindersEnabled = false;

  @Column(name = "reminder_days_before", nullable = false)
  private Integer reminderDaysBefore = 3;

  @Column(name = "reminder_days_after", nullable = false)
  private Integer reminderDaysAfter = 3;

  @Column(name = "max_reminders_per_installment", nullable = false)
  private Integer maxRemindersPerInstallment = 3;

  @Column(name = "minimum_reminder_interval_days", nullable = false)
  private Integer minimumReminderIntervalDays = 2;

  @Column(name = "timezone", nullable = false, length = 64)
  private String timezone = "America/Sao_Paulo";

  @Enumerated(EnumType.STRING)
  @Column(name = "default_reminder_channel", nullable = false, length = 20)
  private NotificationChannel defaultReminderChannel = NotificationChannel.WHATSAPP;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }
}
