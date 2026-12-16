package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppIntegration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsAppIntegrationRepository extends JpaRepository<WhatsAppIntegration, UUID> {

  Optional<WhatsAppIntegration> findByCompanyId(UUID companyId);

  Optional<WhatsAppIntegration> findByPhoneNumberId(String phoneNumberId);

  boolean existsByPhoneNumberIdAndCompanyIdNot(String phoneNumberId, UUID companyId);
}
