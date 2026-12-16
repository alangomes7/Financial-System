package br.com.financial.installment.repository;

import br.com.financial.installment.entity.Installment;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InstallmentRepository extends JpaRepository<Installment, UUID> {

  Optional<Installment> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT i FROM Installment i WHERE i.id = :id AND i.companyId = :companyId")
  Optional<Installment> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  List<Installment> findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
      UUID companyId, UUID saleId);

  List<Installment> findAllByCompanyIdAndSaleIdInOrderBySaleIdAscInstallmentNumberAsc(
      UUID companyId, Collection<UUID> saleIds);

  List<Installment> findAllByCompanyIdOrderByDueDateAscInstallmentNumberAsc(UUID companyId);
}
