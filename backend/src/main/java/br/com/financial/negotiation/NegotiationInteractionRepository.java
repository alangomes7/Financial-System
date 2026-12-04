package br.com.financial.negotiation;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NegotiationInteractionRepository
    extends JpaRepository<NegotiationInteractionModel, UUID> {
  List<NegotiationInteractionModel> findByCompanyIdAndNegotiationIdOrderByOccurredAtAscCreatedAtAsc(
      UUID companyId, UUID negotiationId);
}
