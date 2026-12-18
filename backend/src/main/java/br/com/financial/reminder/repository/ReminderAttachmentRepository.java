package br.com.financial.reminder.repository;

import br.com.financial.reminder.entity.ReminderAttachment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReminderAttachmentRepository extends JpaRepository<ReminderAttachment, UUID> {

  List<ReminderAttachment> findAllByCompanyIdAndReminderIdOrderByCreatedAtAsc(
      UUID companyId, UUID reminderId);

  List<ReminderAttachment> findAllByCompanyIdAndReminderIdInOrderByCreatedAtAsc(
      UUID companyId, Collection<UUID> reminderIds);

  void deleteAllByCompanyIdAndReminderId(UUID companyId, UUID reminderId);

  Optional<ReminderAttachment> findByIdAndCompanyIdAndReminderId(
      UUID id, UUID companyId, UUID reminderId);

  @Query("SELECT a.storageKey FROM ReminderAttachment a WHERE a.storageKey IS NOT NULL")
  Set<String> findAllStorageKeys();
}
