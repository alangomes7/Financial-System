package br.com.financial.reconciliation.repository;

import br.com.financial.reconciliation.entity.CustomerDebit;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerDebitRepository extends JpaRepository<CustomerDebit, UUID> {

  Optional<CustomerDebit> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT d FROM CustomerDebit d WHERE d.id = :id AND d.companyId = :companyId")
  Optional<CustomerDebit> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  Optional<CustomerDebit> findByCompanyIdAndSourceTypeAndSourceId(
      UUID companyId, FinancialSourceType sourceType, UUID sourceId);

  List<CustomerDebit> findAllByCompanyIdAndCustomerIdOrderByCreatedAtDesc(
      UUID companyId, UUID customerId);
}
