package br.com.financial.sale;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository
    extends JpaRepository<PaymentModel, UUID>, JpaSpecificationExecutor<PaymentModel> {

  Optional<PaymentModel> findByIdempotencyKey(String idempotencyKey);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT p FROM PaymentModel p WHERE p.id = :id")
  Optional<PaymentModel> findByIdForUpdate(@Param("id") UUID id);

  List<PaymentModel> findByReversesPaymentIdAndRefundTrueAndStatus(
      UUID reversesPaymentId, PaymentStatus status);
}
