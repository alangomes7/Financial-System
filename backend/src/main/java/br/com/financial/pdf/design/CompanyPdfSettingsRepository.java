package br.com.financial.pdf.design;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyPdfSettingsRepository extends JpaRepository<CompanyPdfSettings, UUID> {

  Optional<CompanyPdfSettings> findByCompanyId(UUID companyId);
}
