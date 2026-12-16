package br.com.financial.company.repository;

import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, UUID> {

  boolean existsByTaxIdentifier(String taxIdentifier);

  boolean existsByTaxIdentifierAndIdNot(String taxIdentifier, UUID id);

  List<Company> findByStatusOrderByCreatedAtDesc(CompanyStatus status);

  List<Company> findAllByOrderByCreatedAtDesc();
}
