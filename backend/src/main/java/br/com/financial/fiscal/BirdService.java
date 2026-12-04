package br.com.financial.fiscal;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BirdService {
  private final BirdRepository birds;
  private final AuditService audit;

  public BirdService(BirdRepository birds, AuditService audit) {
    this.birds = birds;
    this.audit = audit;
  }

  @Transactional
  public BirdResponse create(UUID companyId, BirdRequest request, UUID actorId) {
    if (birds.existsByCompanyIdAndBandNumber(companyId, request.bandNumber().trim())) {
      throw new BusinessRuleException("Já existe uma ave cadastrada com esta anilha.");
    }
    BirdModel bird = new BirdModel();
    bird.setCompanyId(companyId);
    bird.setCommonName(request.commonName().trim());
    bird.setScientificName(request.scientificName().trim());
    bird.setSpecies(request.species().trim());
    bird.setBandNumber(request.bandNumber().trim());
    bird.setBandType(request.bandType().trim());
    bird.setSex(request.sex());
    bird.setBirthDate(request.birthDate());
    bird.setEnvironmentalRegistration(request.environmentalRegistration());
    bird.setBreederRegistration(request.breederRegistration());
    BirdModel saved = birds.saveAndFlush(bird);
    audit.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.FISCAL_BIRD_CREATED,
        "BIRD",
        saved.getId());
    return BirdResponse.from(saved);
  }

  @Transactional(readOnly = true)
  public Page<BirdResponse> list(UUID companyId, BirdStatus status, Pageable pageable) {
    Page<BirdModel> result =
        status == null
            ? birds.findAllByCompanyId(companyId, pageable)
            : birds.findAllByCompanyIdAndStatus(companyId, status, pageable);
    return result.map(BirdResponse::from);
  }

  @Transactional(readOnly = true)
  public BirdResponse get(UUID companyId, UUID id) {
    return BirdResponse.from(
        birds
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Ave não encontrada")));
  }
}
