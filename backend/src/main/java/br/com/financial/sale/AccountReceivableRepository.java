package br.com.financial.sale;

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
public interface AccountReceivableRepository extends JpaRepository<AccountReceivableModel, UUID> {

  @EntityGraph(attributePaths = {"sale", "customer"})
  List<AccountReceivableModel> findBySaleIdOrderByInstallmentNumberAsc(UUID saleId);

  @EntityGraph(attributePaths = {"sale", "customer"})
  Optional<AccountReceivableModel> findWithSaleAndCustomerById(UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"sale", "customer"})
  @Query("SELECT r FROM AccountReceivableModel r WHERE r.id = :id")
  Optional<AccountReceivableModel> findByIdForUpdate(@Param("id") UUID id);

  @EntityGraph(attributePaths = {"sale", "customer"})
  @Query(
      """
      SELECT r FROM AccountReceivableModel r
      WHERE (:customerId IS NULL OR r.customer.id = :customerId)
        AND (:saleId IS NULL OR r.sale.id = :saleId)
        AND (:status IS NULL OR r.status = :status)
        AND (:dueFrom IS NULL OR r.dueDate >= :dueFrom)
        AND (:dueTo IS NULL OR r.dueDate <= :dueTo)
        AND (
          :overdue IS NULL
          OR (
            :overdue = TRUE
            AND r.status IN (br.com.financial.sale.ReceivableStatus.OPEN, br.com.financial.sale.ReceivableStatus.PARTIALLY_PAID)
            AND r.outstandingAmount > 0
            AND r.dueDate < :today
          )
        )
        AND (
          :nonOverdueOpen IS NULL
          OR (
            :nonOverdueOpen = TRUE
            AND r.dueDate >= :today
          )
        )
        AND (
          :search IS NULL
          OR LOWER(r.customer.colaborador) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (r.customer.cpf IS NOT NULL AND LOWER(r.customer.cpf) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<AccountReceivableModel> searchReceivables(
      @Param("search") String search,
      @Param("customerId") UUID customerId,
      @Param("saleId") UUID saleId,
      @Param("status") ReceivableStatus status,
      @Param("overdue") Boolean overdue,
      @Param("nonOverdueOpen") Boolean nonOverdueOpen,
      @Param("dueFrom") LocalDate dueFrom,
      @Param("dueTo") LocalDate dueTo,
      @Param("today") LocalDate today,
      Pageable pageable);
}
