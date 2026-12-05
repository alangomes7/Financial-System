package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WhatsAppTemplateEntity;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsAppTemplateRepository extends JpaRepository<WhatsAppTemplateEntity, UUID> {

  List<WhatsAppTemplateEntity> findByCompanyIdOrderByTemplateNameAscLanguageCodeAsc(UUID companyId);

  List<WhatsAppTemplateEntity> findByCompanyIdAndStatusOrderByTemplateNameAscLanguageCodeAsc(
      UUID companyId, WhatsAppTemplateStatus status);

  Optional<WhatsAppTemplateEntity> findByCompanyIdAndTemplateNameAndLanguageCode(
      UUID companyId, String templateName, String languageCode);

  Optional<WhatsAppTemplateEntity> findByIdAndCompanyId(UUID id, UUID companyId);
}
