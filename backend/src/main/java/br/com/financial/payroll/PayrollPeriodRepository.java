package br.com.financial.payroll;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriodModel, UUID> {
  @EntityGraph(attributePaths = "recipient")
  Page<PayrollPeriodModel> findByCompanyIdAndPeriodStartGreaterThanEqualAndPeriodEndLessThanEqual(
      UUID companyId, LocalDate from, LocalDate to, Pageable pageable);

  @EntityGraph(attributePaths = "recipient")
  Optional<PayrollPeriodModel> findWithRecipientByIdAndCompanyId(UUID id, UUID companyId);
}
