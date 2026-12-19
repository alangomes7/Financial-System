package br.com.financial.sale.repository;

import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleRepository extends JpaRepository<Sale, UUID> {

  Optional<Sale> findByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByCompanyIdAndCustomerId(UUID companyId, UUID customerId);

  @Query("SELECT DISTINCT s.customerId FROM Sale s WHERE s.companyId = :companyId")
  Set<UUID> findDistinctCustomerIdsByCompanyId(@Param("companyId") UUID companyId);

  List<Sale> findAllByCompanyIdOrderBySaleDateDescCreatedAtDesc(UUID companyId);

  List<Sale> findAllByCompanyIdAndCustomerIdOrderBySaleDateDescCreatedAtDesc(
      UUID companyId, UUID customerId);

  List<Sale> findAllByCompanyIdAndStatusOrderBySaleDateDescCreatedAtDesc(
      UUID companyId, SaleStatus status);

  List<Sale> findAllByCompanyIdAndCustomerIdAndStatusOrderBySaleDateDescCreatedAtDesc(
      UUID companyId, UUID customerId, SaleStatus status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM Sale s WHERE s.id = :id AND s.companyId = :companyId")
  Optional<Sale> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @Query("SELECT COALESCE(MAX(s.saleNumber), 0) FROM Sale s WHERE s.companyId = :companyId")
  int findMaxSaleNumberByCompanyId(@Param("companyId") UUID companyId);
}
