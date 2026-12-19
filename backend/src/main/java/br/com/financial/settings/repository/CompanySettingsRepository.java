package br.com.financial.settings.repository;

import br.com.financial.settings.entity.CompanySettings;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompanySettingsRepository extends JpaRepository<CompanySettings, UUID> {

  Optional<CompanySettings> findByCompanyId(UUID companyId);

  @Query("select cs.logoStorageKey from CompanySettings cs where cs.logoStorageKey is not null")
  List<String> findAllLogoStorageKeys();
}
