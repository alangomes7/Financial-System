package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppMessageEntity;
import br.com.financial.whatsapp.entity.WhatsAppMessagePurpose;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WhatsAppMessageRepository extends JpaRepository<WhatsAppMessageEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT m FROM WhatsAppMessageEntity m WHERE m.id = :id")
  Optional<WhatsAppMessageEntity> findByIdForUpdate(@Param("id") UUID id);

  Optional<WhatsAppMessageEntity> findByIdAndCompanyId(UUID id, UUID companyId);

  Optional<WhatsAppMessageEntity> findByCompanyIdAndIdempotencyKey(
      UUID companyId, String idempotencyKey);

  Optional<WhatsAppMessageEntity> findByCompanyIdAndProviderMessageId(
      UUID companyId, String providerMessageId);

  @Query(
      """
      SELECT m FROM WhatsAppMessageEntity m
      WHERE m.companyId = :companyId
        AND (:customerId IS NULL OR m.customerId = :customerId)
        AND (:saleId IS NULL OR m.saleId = :saleId)
        AND (:status IS NULL OR m.status = :status)
        AND (:purpose IS NULL OR m.purpose = :purpose)
      """)
  Page<WhatsAppMessageEntity> search(
      @Param("companyId") UUID companyId,
      @Param("customerId") UUID customerId,
      @Param("saleId") UUID saleId,
      @Param("status") WhatsAppMessageStatus status,
      @Param("purpose") WhatsAppMessagePurpose purpose,
      Pageable pageable);

  @Query(
      value =
          """
          SELECT id FROM whatsapp_messages
          WHERE status IN ('QUEUED', 'RETRYING')
            AND (next_attempt_at IS NULL OR next_attempt_at <= :now)
            AND (locked_until IS NULL OR locked_until <= :now)
          ORDER BY created_at ASC
          LIMIT :limit
          FOR UPDATE SKIP LOCKED
          """,
      nativeQuery = true)
  List<UUID> claimDueOutboxIds(@Param("now") Instant now, @Param("limit") int limit);
}
