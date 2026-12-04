package br.com.financial.auth;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthAccountRepository extends JpaRepository<AuthAccountModel, UUID> {

  Optional<AuthAccountModel> findByEmailIgnoreCase(String email);

  boolean existsByEmailIgnoreCase(String email);

  boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

  Optional<AuthAccountModel> findByCompanyId(UUID companyId);

  List<AuthAccountModel> findAllByCompanyIdIn(Collection<UUID> companyIds);

  long countByAccountType(AccountType accountType);
}
