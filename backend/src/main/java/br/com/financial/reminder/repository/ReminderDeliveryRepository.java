package br.com.financial.reminder.repository;

import br.com.financial.reminder.entity.ReminderDelivery;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderDeliveryRepository extends JpaRepository<ReminderDelivery, UUID> {

  List<ReminderDelivery> findAllByCompanyIdAndReminderIdOrderByAttemptNumberDesc(
      UUID companyId, UUID reminderId);

  List<ReminderDelivery> findAllByCompanyIdAndReminderIdInOrderByAttemptNumberDesc(
      UUID companyId, Collection<UUID> reminderIds);

  Optional<ReminderDelivery> findByCompanyIdAndExternalMessageId(
      UUID companyId, String externalMessageId);

  int countByReminderId(UUID reminderId);
}
