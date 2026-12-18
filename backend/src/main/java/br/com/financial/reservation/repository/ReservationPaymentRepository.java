package br.com.financial.reservation.repository;

import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.entity.ReservationPayment;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationPaymentRepository extends JpaRepository<ReservationPayment, UUID> {

  Optional<ReservationPayment> findByIdAndCompanyIdAndReservationId(
      UUID id, UUID companyId, UUID reservationId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "SELECT p FROM ReservationPayment p WHERE p.id = :id AND p.companyId = :companyId AND p.reservationId = :reservationId")
  Optional<ReservationPayment> findByIdAndCompanyIdAndReservationIdForUpdate(
      @Param("id") UUID id,
      @Param("companyId") UUID companyId,
      @Param("reservationId") UUID reservationId);

  List<ReservationPayment> findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
      UUID companyId, UUID reservationId);

  List<ReservationPayment>
      findAllByCompanyIdAndReservationIdInOrderByPaymentDateDescCreatedAtDesc(
          UUID companyId, Collection<UUID> reservationIds);

  boolean existsByCompanyIdAndReservationIdAndStatus(
      UUID companyId, UUID reservationId, PaymentStatus status);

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
}
