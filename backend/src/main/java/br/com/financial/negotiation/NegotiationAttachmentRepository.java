package br.com.financial.negotiation;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NegotiationAttachmentRepository
    extends JpaRepository<NegotiationAttachmentModel, UUID> {
  List<NegotiationAttachmentModel> findByCompanyIdAndNegotiationIdOrderByCreatedAtDesc(
      UUID companyId, UUID negotiationId);

  Optional<NegotiationAttachmentModel> findByIdAndNegotiationIdAndCompanyId(
      UUID id, UUID negotiationId, UUID companyId);
}
