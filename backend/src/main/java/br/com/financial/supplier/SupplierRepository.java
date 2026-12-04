package br.com.financial.supplier;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SupplierRepository extends JpaRepository<SupplierModel, UUID> {

  Optional<SupplierModel> findByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByCompanyIdAndTaxDocument(UUID companyId, String taxDocument);

  boolean existsByCompanyIdAndTaxDocumentAndIdNot(UUID companyId, String taxDocument, UUID id);

  @Query(
      """
      SELECT s FROM SupplierModel s
      WHERE s.companyId = :companyId
        AND (:active IS NULL OR s.active = :active)
        AND (
          :search IS NULL
          OR LOWER(s.legalName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (s.tradeName IS NOT NULL AND LOWER(s.tradeName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (s.taxDocument IS NOT NULL AND LOWER(s.taxDocument) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (s.contactName IS NOT NULL AND LOWER(s.contactName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (s.email IS NOT NULL AND LOWER(s.email) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<SupplierModel> searchSuppliers(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("active") Boolean active,
      Pageable pageable);
}
