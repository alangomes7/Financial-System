package br.com.financial.reservation.repository;

import br.com.financial.reservation.entity.ReservationStatusHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationStatusHistoryRepository
    extends JpaRepository<ReservationStatusHistory, UUID> {

  List<ReservationStatusHistory> findAllByCompanyIdAndReservationIdOrderByChangedAtAscIdAsc(
      UUID companyId, UUID reservationId);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);
}
