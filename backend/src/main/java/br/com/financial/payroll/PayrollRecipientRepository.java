package br.com.financial.payroll;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayrollRecipientRepository extends JpaRepository<PayrollRecipientModel, UUID> {
  Optional<PayrollRecipientModel> findByIdAndCompanyId(UUID id, UUID companyId);
}
