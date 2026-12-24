package br.com.financial.company.repository;

import br.com.financial.company.entity.CompanyAccount;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyAccountRepository extends JpaRepository<CompanyAccount, UUID> {

  @EntityGraph(attributePaths = "company")
  Optional<CompanyAccount> findByEmailIgnoreCase(String email);

  @EntityGraph(attributePaths = "company")
  Optional<CompanyAccount> findWithCompanyById(UUID id);

  boolean existsByEmailIgnoreCase(String email);

  boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

  Optional<CompanyAccount> findByCompanyId(UUID companyId);

  List<CompanyAccount> findAllByCompanyIdIn(Collection<UUID> companyIds);
}
