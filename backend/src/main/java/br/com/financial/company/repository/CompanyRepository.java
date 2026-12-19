package br.com.financial.company.repository;

import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository extends JpaRepository<Company, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT c FROM Company c WHERE c.id = :id")
  Optional<Company> findByIdForUpdate(@Param("id") UUID id);

  boolean existsByTaxIdentifier(String taxIdentifier);

  boolean existsByTaxIdentifierAndIdNot(String taxIdentifier, UUID id);

  List<Company> findByStatusOrderByCreatedAtDesc(CompanyStatus status);

  List<Company> findAllByOrderByCreatedAtDesc();
}
