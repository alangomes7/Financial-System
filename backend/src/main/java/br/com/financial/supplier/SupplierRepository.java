package br.com.financial.supplier;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SupplierRepository extends JpaRepository<SupplierModel, UUID> {

  boolean existsByTaxDocument(String taxDocument);

  boolean existsByTaxDocumentAndIdNot(String taxDocument, UUID id);

  @Query(
      """
      SELECT s FROM SupplierModel s
      WHERE (:active IS NULL OR s.active = :active)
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
      @Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
