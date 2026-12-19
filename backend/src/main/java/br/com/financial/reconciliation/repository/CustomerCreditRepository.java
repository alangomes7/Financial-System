package br.com.financial.reconciliation.repository;

import br.com.financial.reconciliation.entity.CustomerCredit;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerCreditRepository extends JpaRepository<CustomerCredit, UUID> {

  Optional<CustomerCredit> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT c FROM CustomerCredit c WHERE c.id = :id AND c.companyId = :companyId")
  Optional<CustomerCredit> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  Optional<CustomerCredit> findByCompanyIdAndSourceTypeAndSourceId(
      UUID companyId, FinancialSourceType sourceType, UUID sourceId);

  List<CustomerCredit> findAllByCompanyIdAndCustomerIdOrderByCreatedAtDesc(
      UUID companyId, UUID customerId);
}
