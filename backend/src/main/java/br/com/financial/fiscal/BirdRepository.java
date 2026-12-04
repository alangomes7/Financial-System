package br.com.financial.fiscal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BirdRepository extends JpaRepository<BirdModel, UUID> {
  Page<BirdModel> findAllByCompanyId(UUID companyId, Pageable pageable);

  Page<BirdModel> findAllByCompanyIdAndStatus(UUID companyId, BirdStatus status, Pageable pageable);

  Optional<BirdModel> findByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByCompanyIdAndBandNumber(UUID companyId, String bandNumber);
}
