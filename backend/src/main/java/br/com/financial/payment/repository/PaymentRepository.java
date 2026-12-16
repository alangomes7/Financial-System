package br.com.financial.payment.repository;

import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository
    extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

  interface InstallmentPaidTotal {
    UUID getInstallmentId();

    BigDecimal getTotalPaid();
  }

  Optional<Payment> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT p FROM Payment p WHERE p.id = :id AND p.companyId = :companyId")
  Optional<Payment> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @Query(
      """
      SELECT COALESCE(SUM(p.amount), 0)
      FROM Payment p
      WHERE p.companyId = :companyId
        AND p.installmentId = :installmentId
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      """)
  BigDecimal sumConfirmedAmountByCompanyIdAndInstallmentId(
      @Param("companyId") UUID companyId, @Param("installmentId") UUID installmentId);

  @Query(
      """
      SELECT p.installmentId AS installmentId, COALESCE(SUM(p.amount), 0) AS totalPaid
      FROM Payment p
      WHERE p.companyId = :companyId
        AND p.installmentId IN :installmentIds
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      GROUP BY p.installmentId
      """)
  List<InstallmentPaidTotal> sumConfirmedAmountsByCompanyIdAndInstallmentIds(
      @Param("companyId") UUID companyId,
      @Param("installmentIds") Collection<UUID> installmentIds);

  boolean existsByCompanyIdAndInstallmentIdInAndStatus(
      UUID companyId, Collection<UUID> installmentIds, PaymentStatus status);

  List<Payment> findAllByCompanyIdAndStatusOrderByPaymentDateDescCreatedAtDesc(
      UUID companyId, PaymentStatus status);

  List<Payment> findAllByCompanyIdAndInstallmentIdInOrderByPaymentDateDescCreatedAtDesc(
      UUID companyId, Collection<UUID> installmentIds);

  default Map<UUID, BigDecimal> findConfirmedPaidTotalsMap(
      UUID companyId, Collection<UUID> installmentIds) {
    if (installmentIds == null || installmentIds.isEmpty()) {
      return Map.of();
    }
    return sumConfirmedAmountsByCompanyIdAndInstallmentIds(companyId, installmentIds).stream()
        .collect(
            Collectors.toMap(
                InstallmentPaidTotal::getInstallmentId, InstallmentPaidTotal::getTotalPaid));
  }
}
