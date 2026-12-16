package br.com.financial.settings.repository;

import br.com.financial.settings.entity.CompanySettings;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanySettingsRepository extends JpaRepository<CompanySettings, UUID> {

  Optional<CompanySettings> findByCompanyId(UUID companyId);

  List<CompanySettings> findAllByAutomaticRemindersEnabledTrue();
}
