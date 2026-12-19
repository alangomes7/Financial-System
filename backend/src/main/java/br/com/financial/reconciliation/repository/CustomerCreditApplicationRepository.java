package br.com.financial.reconciliation.repository;

import br.com.financial.reconciliation.entity.CustomerCreditApplication;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerCreditApplicationRepository
    extends JpaRepository<CustomerCreditApplication, UUID> {

  List<CustomerCreditApplication> findAllByCompanyIdAndCreditIdOrderByAppliedAtDesc(
      UUID companyId, UUID creditId);
}
