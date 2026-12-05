package br.com.financial.expense;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AccountPayableRepository extends JpaRepository<AccountPayableModel, UUID> {

  List<AccountPayableModel> findAllByCompanyId(UUID companyId);

  @EntityGraph(attributePaths = {"expense", "expense.category", "supplier"})
  List<AccountPayableModel> findByCompanyIdAndExpenseIdOrderByInstallmentNumberAsc(
      UUID companyId, UUID expenseId);

  @EntityGraph(attributePaths = {"expense", "expense.category", "supplier"})
  Optional<AccountPayableModel> findWithDetailsByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"expense", "expense.category", "supplier"})
  @Query("SELECT p FROM AccountPayableModel p WHERE p.id = :id AND p.companyId = :companyId")
  Optional<AccountPayableModel> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @EntityGraph(attributePaths = {"expense", "expense.category", "supplier"})
  @Query(
      """
      SELECT p FROM AccountPayableModel p
      LEFT JOIN p.supplier s
      WHERE p.companyId = :companyId
        AND (:supplierId IS NULL OR s.id = :supplierId)
        AND (:expenseId IS NULL OR p.expense.id = :expenseId)
        AND (:categoryId IS NULL OR p.expense.category.id = :categoryId)
        AND (:status IS NULL OR p.status = :status)
        AND (:dueFrom IS NULL OR p.dueDate >= :dueFrom)
        AND (:dueTo IS NULL OR p.dueDate <= :dueTo)
        AND (
          :overdue IS NULL
          OR (
            :overdue = TRUE
            AND p.status IN (br.com.financial.expense.PayableStatus.OPEN, br.com.financial.expense.PayableStatus.PARTIALLY_PAID)
            AND p.outstandingAmount > 0
            AND p.dueDate < :today
          )
        )
        AND (
          :nonOverdueOpen IS NULL
          OR (
            :nonOverdueOpen = TRUE
            AND p.dueDate >= :today
          )
        )
        AND (
          :search IS NULL
          OR LOWER(p.expense.description) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR LOWER(p.expense.category.name) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (p.supplierName IS NOT NULL AND LOWER(p.supplierName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (s IS NOT NULL AND LOWER(s.legalName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (s IS NOT NULL AND s.tradeName IS NOT NULL AND LOWER(s.tradeName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<AccountPayableModel> searchPayables(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("supplierId") UUID supplierId,
      @Param("expenseId") UUID expenseId,
      @Param("categoryId") UUID categoryId,
      @Param("status") PayableStatus status,
      @Param("overdue") Boolean overdue,
      @Param("nonOverdueOpen") Boolean nonOverdueOpen,
      @Param("dueFrom") LocalDate dueFrom,
      @Param("dueTo") LocalDate dueTo,
      @Param("today") LocalDate today,
      Pageable pageable);
}
