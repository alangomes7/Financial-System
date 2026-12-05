package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppWebhookEventEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WhatsAppWebhookEventRepository
    extends JpaRepository<WhatsAppWebhookEventEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT e FROM WhatsAppWebhookEventEntity e WHERE e.id = :id")
  Optional<WhatsAppWebhookEventEntity> findByIdForUpdate(@Param("id") UUID id);

  boolean existsByEventKey(String eventKey);

  @Query(
      """
      SELECT e FROM WhatsAppWebhookEventEntity e
      WHERE e.processedAt IS NULL
        AND (e.nextRetryAt IS NULL OR e.nextRetryAt <= :now)
      ORDER BY e.receivedAt ASC
      """)
  List<WhatsAppWebhookEventEntity> findPendingForProcessing(
      @Param("now") Instant now, Pageable pageable);
}
