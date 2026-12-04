package br.com.financial.negotiation;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NegotiationRepository extends JpaRepository<NegotiationModel, UUID> {
  @EntityGraph(attributePaths = {"customer", "receivable"})
  Optional<NegotiationModel> findWithDetailsByIdAndCompanyId(UUID id, UUID companyId);

  @EntityGraph(attributePaths = {"customer", "receivable"})
  @Query(
      "select n from NegotiationModel n where n.companyId = :companyId and (:customerId is null or n.customer.id=:customerId) and (:receivableId is null or n.receivable.id=:receivableId) and (:status is null or n.status=:status) and (:pending is null or (:pending=true and n.status in (br.com.financial.negotiation.NegotiationStatus.OPEN,br.com.financial.negotiation.NegotiationStatus.AGREED) and n.nextFollowUpDate is not null and n.nextFollowUpDate>=:today)) and (:overdue is null or (:overdue=true and n.status in (br.com.financial.negotiation.NegotiationStatus.OPEN,br.com.financial.negotiation.NegotiationStatus.AGREED) and n.nextFollowUpDate is not null and n.nextFollowUpDate<:today))")
  Page<NegotiationModel> search(
      @Param("companyId") UUID companyId,
      @Param("customerId") UUID customerId,
      @Param("receivableId") UUID receivableId,
      @Param("status") NegotiationStatus status,
      @Param("pending") Boolean pending,
      @Param("overdue") Boolean overdue,
      @Param("today") LocalDate today,
      Pageable pageable);
}
