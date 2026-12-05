package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppMediaEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsAppMediaRepository extends JpaRepository<WhatsAppMediaEntity, UUID> {

  Optional<WhatsAppMediaEntity> findByCompanyIdAndMessageId(UUID companyId, UUID messageId);

  List<WhatsAppMediaEntity> findByCompanyIdAndMessageIdIn(
      UUID companyId, Collection<UUID> messageIds);

  Optional<WhatsAppMediaEntity> findByIdAndCompanyId(UUID id, UUID companyId);
}
