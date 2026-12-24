package br.com.financial.reservation.repository;

import br.com.financial.reservation.entity.ReservationItem;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationItemRepository extends JpaRepository<ReservationItem, UUID> {

  List<ReservationItem> findAllByCompanyIdAndReservationIdOrderByIdAsc(
      UUID companyId, UUID reservationId);

  List<ReservationItem> findAllByCompanyIdAndReservationIdInOrderByReservationIdAscIdAsc(
      UUID companyId, Collection<UUID> reservationIds);

  boolean existsByCompanyIdAndProductId(UUID companyId, UUID productId);

  @Query("SELECT DISTINCT ri.productId FROM ReservationItem ri WHERE ri.companyId = :companyId")
  Set<UUID> findDistinctProductIdsByCompanyId(@Param("companyId") UUID companyId);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);
}
