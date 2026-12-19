package br.com.financial.reconciliation.repository;

import br.com.financial.reconciliation.entity.FinancialSourceType;
import br.com.financial.reconciliation.entity.PaymentReconciliationAdjustment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentReconciliationAdjustmentRepository
    extends JpaRepository<PaymentReconciliationAdjustment, UUID> {

  List<PaymentReconciliationAdjustment> findAllByCompanyIdAndCustomerIdOrderByCreatedAtDesc(
      UUID companyId, UUID customerId);

  List<PaymentReconciliationAdjustment>
      findAllByCompanyIdAndSourceTypeAndSourceIdOrderByCreatedAtDesc(
          UUID companyId, FinancialSourceType sourceType, UUID sourceId);
}
