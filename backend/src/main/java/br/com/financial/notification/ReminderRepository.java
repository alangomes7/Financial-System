package br.com.financial.notification;

import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ReminderRepository extends JpaRepository<ReminderModel, UUID> {
  Optional<ReminderModel> findByCompanyIdAndDeduplicationKey(UUID companyId, String key);

  Optional<ReminderModel> findByIdAndCompanyId(UUID id, UUID companyId);

  @EntityGraph(attributePaths = {"customer", "sale", "receivable", "rule"})
  Optional<ReminderModel> findWithDetailsByIdAndCompanyId(UUID id, UUID companyId);

  Optional<ReminderModel> findByProviderMessageId(String providerMessageId);

  @EntityGraph(attributePaths = {"customer", "sale", "receivable", "rule"})
  Page<ReminderModel> findAllByCompanyIdOrderByScheduledAtDesc(UUID companyId, Pageable pageable);

  @EntityGraph(attributePaths = {"customer", "sale", "receivable", "rule"})
  @Query(
      """
      SELECT r FROM ReminderModel r
      WHERE r.companyId = :companyId
        AND (:customerId IS NULL OR r.customer.id = :customerId)
        AND (:saleId IS NULL OR r.sale.id = :saleId)
        AND (:receivableId IS NULL OR r.receivable.id = :receivableId)
        AND (:channel IS NULL OR r.channel = :channel)
        AND (:status IS NULL OR r.status = :status)
        AND (
          :search IS NULL
          OR LOWER(r.customer.colaborador) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (r.recipientPhone IS NOT NULL AND LOWER(r.recipientPhone) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (r.messageContent IS NOT NULL AND LOWER(r.messageContent) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<ReminderModel> searchReminders(
      @Param("companyId") UUID companyId,
      @Param("customerId") UUID customerId,
      @Param("saleId") UUID saleId,
      @Param("receivableId") UUID receivableId,
      @Param("channel") NotificationChannel channel,
      @Param("status") ReminderStatus status,
      @Param("search") String search,
      Pageable pageable);

  @EntityGraph(attributePaths = {"customer", "sale", "receivable", "rule"})
  @Query(
      "select r from ReminderModel r where r.companyId = :companyId and r.status in (br.com.financial.notification.ReminderStatus.PENDING,br.com.financial.notification.ReminderStatus.FAILED) and r.receivable is not null and r.scheduledAt<=:now and (r.nextAttemptAt is null or r.nextAttemptAt<=:now) order by r.scheduledAt asc")
  List<ReminderModel> findDueByCompanyId(
      @Param("companyId") UUID companyId, @Param("now") Instant now, Pageable pageable);
}
