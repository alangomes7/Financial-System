package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppIntegrationEntity;
import br.com.financial.whatsapp.entity.WhatsAppIntegrationStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsAppIntegrationRepository
    extends JpaRepository<WhatsAppIntegrationEntity, UUID> {

  Optional<WhatsAppIntegrationEntity> findByCompanyId(UUID companyId);

  Optional<WhatsAppIntegrationEntity> findByPhoneNumberIdAndStatus(
      String phoneNumberId, WhatsAppIntegrationStatus status);

  boolean existsByPhoneNumberIdAndStatusAndCompanyIdNot(
      String phoneNumberId, WhatsAppIntegrationStatus status, UUID companyId);

  long countByStatus(WhatsAppIntegrationStatus status);
}
