package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatusEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsAppMessageStatusRepository
    extends JpaRepository<WhatsAppMessageStatusEntity, UUID> {

  List<WhatsAppMessageStatusEntity> findByCompanyIdAndMessageIdOrderByOccurredAtAscCreatedAtAsc(
      UUID companyId, UUID messageId);

  boolean existsByMessageIdAndWebhookEventIdAndStatus(
      UUID messageId, UUID webhookEventId, WhatsAppMessageStatus status);
}
