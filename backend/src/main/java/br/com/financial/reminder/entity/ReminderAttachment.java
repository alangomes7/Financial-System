package br.com.financial.reminder.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "reminder_attachments")
public class ReminderAttachment {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "reminder_id", nullable = false, updatable = false)
  private UUID reminderId;

  @Column(name = "file_name", nullable = false, updatable = false, length = 255)
  private String fileName;

  @Column(name = "file_url", nullable = false, updatable = false, columnDefinition = "TEXT")
  private String fileUrl;

  @Column(name = "file_type", nullable = false, updatable = false, length = 100)
  private String fileType;

  @Column(name = "file_size", nullable = false, updatable = false)
  private Long fileSize;

  @Column(name = "storage_key", updatable = false, length = 500)
  private String storageKey;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = Instant.now();
    }
  }
}
