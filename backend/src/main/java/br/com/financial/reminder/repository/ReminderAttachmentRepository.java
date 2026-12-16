package br.com.financial.reminder.repository;

import br.com.financial.reminder.entity.ReminderAttachment;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderAttachmentRepository extends JpaRepository<ReminderAttachment, UUID> {

  List<ReminderAttachment> findAllByCompanyIdAndReminderIdOrderByCreatedAtAsc(
      UUID companyId, UUID reminderId);

  List<ReminderAttachment> findAllByCompanyIdAndReminderIdInOrderByCreatedAtAsc(
      UUID companyId, Collection<UUID> reminderIds);

  void deleteAllByCompanyIdAndReminderId(UUID companyId, UUID reminderId);
}
