package br.com.financial.inventory.repository;

import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.entity.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {

  List<StockMovement> findAllByCompanyIdOrderByCreatedAtDesc(UUID companyId);

  List<StockMovement> findAllByCompanyIdAndProductIdOrderByCreatedAtDesc(
      UUID companyId, UUID productId);

  List<StockMovement> findAllByCompanyIdAndMovementTypeOrderByCreatedAtDesc(
      UUID companyId, StockMovementType movementType);

  List<StockMovement> findAllByCompanyIdAndProductIdAndMovementTypeOrderByCreatedAtDesc(
      UUID companyId, UUID productId, StockMovementType movementType);

  List<StockMovement>
      findAllByCompanyIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
          UUID companyId, Instant retentionCutoff);

  List<StockMovement>
      findAllByCompanyIdAndProductIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
          UUID companyId, UUID productId, Instant retentionCutoff);

  List<StockMovement>
      findAllByCompanyIdAndMovementTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
          UUID companyId, StockMovementType movementType, Instant retentionCutoff);

  List<StockMovement>
      findAllByCompanyIdAndProductIdAndMovementTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
          UUID companyId,
          UUID productId,
          StockMovementType movementType,
          Instant retentionCutoff);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      DELETE FROM StockMovement sm
      WHERE sm.companyId = :companyId
        AND sm.createdAt < :cutoff
        AND sm.reservationId IS NOT NULL
        AND EXISTS (
          SELECT 1
          FROM Reservation r
          WHERE r.companyId = sm.companyId
            AND r.id = sm.reservationId
            AND r.status <> :cancelledStatus
            AND r.totalAmount > 0
            AND (
              SELECT COALESCE(SUM(p.amount), 0)
              FROM ReservationPayment p
              WHERE p.companyId = r.companyId
                AND p.reservationId = r.id
                AND p.status = :confirmedPaymentStatus
            ) >= r.totalAmount
        )
      """)
  int deleteEligiblePaidTransactionMovementsOlderThan(
      @Param("companyId") UUID companyId,
      @Param("cutoff") Instant cutoff,
      @Param("cancelledStatus") ReservationStatus cancelledStatus,
      @Param("confirmedPaymentStatus") PaymentStatus confirmedPaymentStatus);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);

  void deleteAllByCompanyIdAndProductId(UUID companyId, UUID productId);
}
