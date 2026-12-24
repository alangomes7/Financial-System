package br.com.financial.reservation.repository;

import br.com.financial.reservation.entity.ReservationInstallment;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationInstallmentRepository
    extends JpaRepository<ReservationInstallment, UUID> {

  Optional<ReservationInstallment> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT ri FROM ReservationInstallment ri WHERE ri.id = :id AND ri.companyId = :companyId")
  Optional<ReservationInstallment> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "SELECT ri FROM ReservationInstallment ri WHERE ri.id = :id AND ri.companyId = :companyId AND ri.reservationId = :reservationId")
  Optional<ReservationInstallment> findByIdAndCompanyIdAndReservationIdForUpdate(
      @Param("id") UUID id,
      @Param("companyId") UUID companyId,
      @Param("reservationId") UUID reservationId);

  List<ReservationInstallment> findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
      UUID companyId, UUID reservationId);

  List<ReservationInstallment>
      findAllByCompanyIdAndReservationIdInOrderByReservationIdAscInstallmentNumberAsc(
          UUID companyId, Collection<UUID> reservationIds);

  List<ReservationInstallment> findAllByCompanyIdOrderByDueDateAscInstallmentNumberAsc(
      UUID companyId);

  @Query(
      "SELECT COALESCE(MAX(ri.installmentNumber), 0) FROM ReservationInstallment ri WHERE ri.companyId = :companyId AND ri.reservationId = :reservationId")
  int findMaxInstallmentNumberByCompanyIdAndReservationId(
      @Param("companyId") UUID companyId, @Param("reservationId") UUID reservationId);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);
}
