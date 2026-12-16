package br.com.financial.reminder.repository;

import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.reminder.entity.Reminder;
import br.com.financial.reminder.entity.ReminderTriggerType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReminderRepository
    extends JpaRepository<Reminder, UUID>, JpaSpecificationExecutor<Reminder> {

  Optional<Reminder> findByIdAndCompanyId(UUID id, UUID companyId);

  Optional<Reminder> findByCompanyIdAndExternalMessageId(UUID companyId, String externalMessageId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM Reminder r WHERE r.id = :id AND r.companyId = :companyId")
  Optional<Reminder> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM Reminder r WHERE r.id = :id")
  Optional<Reminder> findByIdForUpdate(@Param("id") UUID id);

  boolean existsByCompanyIdAndIdempotencyKey(UUID companyId, String idempotencyKey);

  long countByCompanyIdAndInstallmentIdAndTriggerTypeAndStatusNot(
      UUID companyId,
      UUID installmentId,
      ReminderTriggerType triggerType,
      NotificationStatus excludedStatus);

  Optional<Reminder> findTopByCompanyIdAndInstallmentIdAndTriggerTypeAndStatusNotOrderByCreatedAtDesc(
      UUID companyId,
      UUID installmentId,
      ReminderTriggerType triggerType,
      NotificationStatus excludedStatus);

  @Query(
      value =
          """
          SELECT id FROM reminders
          WHERE (status = 'PENDING' AND (scheduled_at IS NULL OR scheduled_at <= :now))
             OR (status = 'FAILED' AND next_retry_at IS NOT NULL AND next_retry_at <= :now AND retry_count < max_retries)
          ORDER BY COALESCE(scheduled_at, created_at) ASC
          LIMIT :batchSize
          """,
      nativeQuery = true)
  List<UUID> findDueOrRetryableReminderIds(
      @Param("now") Instant now, @Param("batchSize") int batchSize);
}
