package br.com.financial.payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CashAccountRepository extends JpaRepository<CashAccountModel, UUID> {

  List<CashAccountModel> findAllByCompanyIdOrderByNameAsc(UUID companyId);

  List<CashAccountModel> findByCompanyIdAndActiveOrderByNameAsc(UUID companyId, boolean active);

  Optional<CashAccountModel> findByCompanyIdAndNameIgnoreCase(UUID companyId, String name);

  Optional<CashAccountModel> findByIdAndCompanyId(UUID id, UUID companyId);
}
