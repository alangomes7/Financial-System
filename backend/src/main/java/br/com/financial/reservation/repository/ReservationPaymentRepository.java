package br.com.financial.reservation.repository;

import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.entity.ReservationPayment;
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

public interface ReservationPaymentRepository
    extends JpaRepository<ReservationPayment, UUID>, JpaSpecificationExecutor<ReservationPayment> {

  Optional<ReservationPayment> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT p FROM ReservationPayment p WHERE p.id = :id AND p.companyId = :companyId")
  Optional<ReservationPayment> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  Optional<ReservationPayment> findByIdAndCompanyIdAndReservationId(
      UUID id, UUID companyId, UUID reservationId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "SELECT p FROM ReservationPayment p WHERE p.id = :id AND p.companyId = :companyId AND p.reservationId = :reservationId")
  Optional<ReservationPayment> findByIdAndCompanyIdAndReservationIdForUpdate(
      @Param("id") UUID id,
      @Param("companyId") UUID companyId,
      @Param("reservationId") UUID reservationId);

  List<ReservationPayment> findAllByCompanyIdOrderByPaymentDateDescCreatedAtDesc(UUID companyId);

  List<ReservationPayment> findAllByCompanyIdAndStatusOrderByPaymentDateDescCreatedAtDesc(
      UUID companyId, PaymentStatus status);

  List<ReservationPayment> findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
      UUID companyId, UUID reservationId);

  List<ReservationPayment>
      findAllByCompanyIdAndReservationIdInOrderByPaymentDateDescCreatedAtDesc(
          UUID companyId, Collection<UUID> reservationIds);

  List<ReservationPayment>
      findAllByCompanyIdAndReservationInstallmentIdInOrderByPaymentDateDescCreatedAtDesc(
          UUID companyId, Collection<UUID> installmentIds);

  boolean existsByCompanyIdAndReservationIdAndStatus(
      UUID companyId, UUID reservationId, PaymentStatus status);

  boolean existsByCompanyIdAndReservationIdAndDownPaymentTrueAndStatus(
      UUID companyId, UUID reservationId, PaymentStatus status);

  Optional<ReservationPayment>
      findFirstByCompanyIdAndReservationIdAndDownPaymentTrueAndStatusOrderByCreatedAtAsc(
          UUID companyId, UUID reservationId, PaymentStatus status);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);

  @Query(
      """
      SELECT COALESCE(SUM(p.amount), 0)
      FROM ReservationPayment p
      WHERE p.companyId = :companyId
        AND p.reservationId = :reservationId
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      """)
  BigDecimal sumConfirmedAmountByCompanyIdAndReservationId(
      @Param("companyId") UUID companyId, @Param("reservationId") UUID reservationId);

  @Query(
      """
      SELECT COALESCE(SUM(p.amount), 0)
      FROM ReservationPayment p
      WHERE p.companyId = :companyId
        AND p.reservationInstallmentId = :reservationInstallmentId
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      """)
  BigDecimal sumConfirmedAmountByCompanyIdAndReservationInstallmentId(
      @Param("companyId") UUID companyId,
      @Param("reservationInstallmentId") UUID reservationInstallmentId);

  interface ReservationInstallmentPaidTotal {
    UUID getReservationInstallmentId();

    BigDecimal getTotalPaid();
  }

  @Query(
      """
      SELECT p.reservationInstallmentId AS reservationInstallmentId, COALESCE(SUM(p.amount), 0) AS totalPaid
      FROM ReservationPayment p
      WHERE p.companyId = :companyId
        AND p.reservationInstallmentId IN :installmentIds
        AND p.status = br.com.financial.payment.entity.PaymentStatus.CONFIRMED
      GROUP BY p.reservationInstallmentId
      """)
  List<ReservationInstallmentPaidTotal> sumConfirmedAmountsByCompanyIdAndReservationInstallmentIds(
      @Param("companyId") UUID companyId,
      @Param("installmentIds") Collection<UUID> installmentIds);

  default Map<UUID, BigDecimal> findConfirmedPaidTotalsByInstallmentMap(
      UUID companyId, Collection<UUID> installmentIds) {
    if (installmentIds == null || installmentIds.isEmpty()) {
      return Map.of();
    }
    return sumConfirmedAmountsByCompanyIdAndReservationInstallmentIds(companyId, installmentIds)
        .stream()
        .collect(
            Collectors.toMap(
                ReservationInstallmentPaidTotal::getReservationInstallmentId,
                ReservationInstallmentPaidTotal::getTotalPaid));
  }
}
