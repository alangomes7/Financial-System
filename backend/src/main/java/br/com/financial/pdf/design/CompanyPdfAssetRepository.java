package br.com.financial.pdf.design;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompanyPdfAssetRepository extends JpaRepository<CompanyPdfAsset, UUID> {

  List<CompanyPdfAsset> findAllByCompanyIdOrderByCreatedAtDesc(UUID companyId);

  Optional<CompanyPdfAsset> findByIdAndCompanyId(UUID id, UUID companyId);

  List<CompanyPdfAsset> findAllByCompanyIdAndIdIn(UUID companyId, Collection<UUID> ids);

  @Query("SELECT a.storageKey FROM CompanyPdfAsset a WHERE a.storageKey IS NOT NULL")
  List<String> findAllStorageKeys();
}
