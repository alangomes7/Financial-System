package br.com.financial.expense;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ExpenseRepository extends JpaRepository<ExpenseModel, UUID> {

  boolean existsByIdAndCompanyId(UUID id, UUID companyId);

  Optional<ExpenseModel> findByIdAndCompanyId(UUID id, UUID companyId);

  @EntityGraph(attributePaths = {"category", "supplier"})
  Optional<ExpenseModel> findWithDetailsByIdAndCompanyId(UUID id, UUID companyId);

  @EntityGraph(attributePaths = {"category", "supplier"})
  @Query(
      """
      SELECT e FROM ExpenseModel e
      WHERE e.companyId = :companyId
        AND (:categoryId IS NULL OR e.category.id = :categoryId)
        AND (:supplierId IS NULL OR e.supplier.id = :supplierId)
        AND (:status IS NULL OR e.status = :status)
        AND (:recurring IS NULL OR e.recurring = :recurring)
        AND (:issueFrom IS NULL OR e.issueDate >= :issueFrom)
        AND (:issueTo IS NULL OR e.issueDate <= :issueTo)
        AND (
          :search IS NULL
          OR LOWER(e.description) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR LOWER(e.category.name) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR LOWER(e.supplier.legalName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (e.supplier.tradeName IS NOT NULL AND LOWER(e.supplier.tradeName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<ExpenseModel> searchExpenses(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("categoryId") UUID categoryId,
      @Param("supplierId") UUID supplierId,
      @Param("status") ExpenseStatus status,
      @Param("recurring") Boolean recurring,
      @Param("issueFrom") LocalDate issueFrom,
      @Param("issueTo") LocalDate issueTo,
      Pageable pageable);
}
