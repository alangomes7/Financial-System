package br.com.financial.company;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository extends JpaRepository<CompanyModel, UUID> {

  boolean existsByIdAndActiveTrue(UUID id);

  List<CompanyModel> findAllByActiveTrue();

  @Query(
      """
      SELECT c FROM CompanyModel c
      WHERE (:active IS NULL OR c.active = :active)
        AND (
          :search IS NULL
          OR LOWER(c.legalName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR LOWER(c.displayName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (c.contactEmail IS NOT NULL AND LOWER(c.contactEmail) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<CompanyModel> searchCompanies(
      @Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
