package br.com.financial.notification;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderRuleRepository extends JpaRepository<ReminderRuleModel, UUID> {
  List<ReminderRuleModel> findAllByCompanyIdOrderByEventTypeAscDayOffsetAsc(UUID companyId);

  List<ReminderRuleModel> findByCompanyIdAndEnabledTrue(UUID companyId);

  Optional<ReminderRuleModel> findByIdAndCompanyId(UUID id, UUID companyId);
}
