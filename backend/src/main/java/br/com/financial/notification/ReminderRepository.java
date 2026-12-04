package br.com.financial.notification;

import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ReminderRepository extends JpaRepository<ReminderModel, UUID> {
  Optional<ReminderModel> findByCompanyIdAndDeduplicationKey(UUID companyId, String key);

  Optional<ReminderModel> findByIdAndCompanyId(UUID id, UUID companyId);

  @EntityGraph(attributePaths = {"receivable", "receivable.customer", "rule"})
  Page<ReminderModel> findAllByCompanyIdOrderByScheduledAtDesc(UUID companyId, Pageable pageable);

  @EntityGraph(attributePaths = {"receivable", "receivable.customer", "rule"})
  @Query(
      "select r from ReminderModel r where r.companyId = :companyId and r.status in (br.com.financial.notification.ReminderStatus.PENDING,br.com.financial.notification.ReminderStatus.FAILED) and r.scheduledAt<=:now and (r.nextAttemptAt is null or r.nextAttemptAt<=:now) order by r.scheduledAt asc")
  List<ReminderModel> findDueByCompanyId(
      @Param("companyId") UUID companyId, @Param("now") Instant now, Pageable pageable);
}
