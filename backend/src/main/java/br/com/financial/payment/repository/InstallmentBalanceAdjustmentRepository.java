package br.com.financial.payment.repository;

import br.com.financial.payment.entity.InstallmentBalanceAdjustment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InstallmentBalanceAdjustmentRepository
    extends JpaRepository<InstallmentBalanceAdjustment, UUID> {

  List<InstallmentBalanceAdjustment>
      findAllByCompanyIdAndPaymentIdAndReversedFalseOrderByCreatedAtAsc(
          UUID companyId, UUID paymentId);

  List<InstallmentBalanceAdjustment> findAllByCompanyIdAndReservationIdOrderByCreatedAtAsc(
      UUID companyId, UUID reservationId);

  void deleteAllByCompanyIdAndPaymentId(UUID companyId, UUID paymentId);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);
}
