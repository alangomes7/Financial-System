package br.com.financial.notification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderAttachmentRepository extends JpaRepository<ReminderAttachmentModel, UUID> {

  List<ReminderAttachmentModel> findByCompanyIdAndReminderIdOrderByCreatedAtAsc(
      UUID companyId, UUID reminderId);

  Optional<ReminderAttachmentModel> findByIdAndReminderIdAndCompanyId(
      UUID id, UUID reminderId, UUID companyId);

  Optional<ReminderAttachmentModel> findByWhatsappMessageId(String whatsappMessageId);
}
