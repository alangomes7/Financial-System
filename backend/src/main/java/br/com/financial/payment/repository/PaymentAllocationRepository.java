package br.com.financial.payment.repository;

import br.com.financial.payment.entity.PaymentAllocation;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, UUID> {

  List<PaymentAllocation> findAllByCompanyIdAndPaymentIdOrderByAllocationOrderAsc(
      UUID companyId, UUID paymentId);

  List<PaymentAllocation> findAllByCompanyIdAndPaymentIdInOrderByPaymentIdAscAllocationOrderAsc(
      UUID companyId, Collection<UUID> paymentIds);

  List<PaymentAllocation> findAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);

  void deleteAllByCompanyIdAndPaymentId(UUID companyId, UUID paymentId);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);

  @Query(
      """
      SELECT DISTINCT pa.paymentId
      FROM PaymentAllocation pa
      WHERE pa.companyId = :companyId
        AND pa.installmentId = :installmentId
      """)
  Set<UUID> findPaymentIdsByCompanyIdAndInstallmentId(
      @Param("companyId") UUID companyId, @Param("installmentId") UUID installmentId);

  @Query(
      """
      SELECT COALESCE(SUM(pa.allocatedAmount), 0)
      FROM PaymentAllocation pa
      JOIN ReservationPayment p ON p.id = pa.paymentId
      WHERE pa.companyId = :companyId
        AND pa.installmentId = :installmentId
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      """)
  BigDecimal sumConfirmedAllocatedByCompanyIdAndInstallmentId(
      @Param("companyId") UUID companyId, @Param("installmentId") UUID installmentId);

  interface InstallmentAllocatedTotal {
    UUID getInstallmentId();

    BigDecimal getTotalPaid();
  }

  @Query(
      """
      SELECT pa.installmentId AS installmentId, COALESCE(SUM(pa.allocatedAmount), 0) AS totalPaid
      FROM PaymentAllocation pa
      JOIN ReservationPayment p ON p.id = pa.paymentId
      WHERE pa.companyId = :companyId
        AND pa.installmentId IN :installmentIds
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      GROUP BY pa.installmentId
      """)
  List<InstallmentAllocatedTotal> sumConfirmedAllocatedByCompanyIdAndInstallmentIds(
      @Param("companyId") UUID companyId, @Param("installmentIds") Collection<UUID> installmentIds);

  default Map<UUID, BigDecimal> findConfirmedPaidTotalsByInstallmentMap(
      UUID companyId, Collection<UUID> installmentIds) {
    if (installmentIds == null || installmentIds.isEmpty()) {
      return Map.of();
    }
    return sumConfirmedAllocatedByCompanyIdAndInstallmentIds(companyId, installmentIds).stream()
        .collect(
            Collectors.toMap(
                InstallmentAllocatedTotal::getInstallmentId,
                InstallmentAllocatedTotal::getTotalPaid));
  }
}
