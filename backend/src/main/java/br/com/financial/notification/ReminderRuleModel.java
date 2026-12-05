package br.com.financial.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "reminder_rules")
public class ReminderRuleModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(nullable = false)
  private String name;

  @Column(name = "day_offset", nullable = false)
  private int dayOffset;

  @Enumerated(EnumType.STRING)
  @Column(name = "event_type", nullable = false)
  private ReminderEventType eventType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private NotificationChannel channel;

  @Column(nullable = false)
  private boolean enabled = true;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public String getName() {
    return name;
  }

  public int getDayOffset() {
    return dayOffset;
  }

  public ReminderEventType getEventType() {
    return eventType;
  }

  public NotificationChannel getChannel() {
    return channel;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setName(String v) {
    name = v;
  }

  public void setDayOffset(int v) {
    dayOffset = v;
  }

  public void setEventType(ReminderEventType v) {
    eventType = v;
  }

  public void setChannel(NotificationChannel v) {
    channel = v;
  }

  public void setEnabled(boolean v) {
    enabled = v;
  }
}
