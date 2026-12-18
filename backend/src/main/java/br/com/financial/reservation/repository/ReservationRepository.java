package br.com.financial.reservation.repository;

import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

  Optional<Reservation> findByIdAndCompanyId(UUID id, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM Reservation r WHERE r.id = :id AND r.companyId = :companyId")
  Optional<Reservation> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  List<Reservation> findAllByCompanyIdOrderByReservationDateDescCreatedAtDesc(UUID companyId);

  List<Reservation> findAllByCompanyIdAndCustomerIdOrderByReservationDateDescCreatedAtDesc(
      UUID companyId, UUID customerId);

  List<Reservation> findAllByCompanyIdAndStatusOrderByReservationDateDescCreatedAtDesc(
      UUID companyId, ReservationStatus status);

  List<Reservation>
      findAllByCompanyIdAndCustomerIdAndStatusOrderByReservationDateDescCreatedAtDesc(
          UUID companyId, UUID customerId, ReservationStatus status);
}
