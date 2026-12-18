package br.com.financial.reservation.repository;

import br.com.financial.reservation.entity.ReservationItem;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationItemRepository extends JpaRepository<ReservationItem, UUID> {

  List<ReservationItem> findAllByCompanyIdAndReservationIdOrderByIdAsc(
      UUID companyId, UUID reservationId);

  List<ReservationItem> findAllByCompanyIdAndReservationIdInOrderByReservationIdAscIdAsc(
      UUID companyId, Collection<UUID> reservationIds);
}
