package br.com.financial.notification;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderDeliveryAttemptRepository
    extends JpaRepository<ReminderDeliveryAttemptModel, UUID> {
  List<ReminderDeliveryAttemptModel> findByCompanyIdAndReminderIdOrderByAttemptedAtDesc(
      UUID companyId, UUID reminderId);
}
