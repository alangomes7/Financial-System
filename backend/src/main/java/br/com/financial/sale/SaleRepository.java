package br.com.financial.sale;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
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
public interface SaleRepository extends JpaRepository<SaleModel, UUID> {

  boolean existsByIdAndCompanyId(UUID id, UUID companyId);

  @EntityGraph(attributePaths = {"customer"})
  Optional<SaleModel> findWithCustomerByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"customer"})
  @Query("SELECT s FROM SaleModel s WHERE s.id = :id AND s.companyId = :companyId")
  Optional<SaleModel> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @EntityGraph(attributePaths = {"customer"})
  @Query(
      """
      SELECT s FROM SaleModel s
      WHERE s.companyId = :companyId
        AND (:customerId IS NULL OR s.customer.id = :customerId)
        AND (:status IS NULL OR s.status = :status)
        AND (
          :overdue IS NULL
          OR (
            :overdue = TRUE
            AND s.status IN (br.com.financial.sale.SaleStatus.PENDING, br.com.financial.sale.SaleStatus.PARTIALLY_PAID)
            AND EXISTS (
              SELECT r.id FROM AccountReceivableModel r
              WHERE r.sale = s
                AND r.companyId = :companyId
                AND r.status IN (br.com.financial.sale.ReceivableStatus.OPEN, br.com.financial.sale.ReceivableStatus.PARTIALLY_PAID)
                AND r.outstandingAmount > 0
                AND r.dueDate < :today
            )
          )
        )
        AND (
          :search IS NULL
          OR LOWER(s.customer.colaborador) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (s.customer.cpf IS NOT NULL AND LOWER(s.customer.cpf) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (s.notes IS NOT NULL AND LOWER(s.notes) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<SaleModel> searchSales(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("customerId") UUID customerId,
      @Param("status") SaleStatus status,
      @Param("overdue") Boolean overdue,
      @Param("today") LocalDate today,
      Pageable pageable);
}
