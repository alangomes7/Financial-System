package br.com.financial.company;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

  private static final Set<String> AVAILABLE_TIMEZONES = ZoneId.getAvailableZoneIds();

  private final CompanyRepository companyRepository;
  private final AuditService auditService;

  public CompanyService(CompanyRepository companyRepository, AuditService auditService) {
    this.companyRepository = companyRepository;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public CompanySettingsResponse getSettings() {
    return companyRepository
        .findBySingletonKeyTrue()
        .map(this::toResponse)
        .orElseThrow(
            () -> new ResourceNotFoundException("Company settings have not been configured"));
  }

  @Transactional
  public CompanySettingsResponse updateSettings(CompanySettingsRequest request, UUID actorId) {
    String timezone = request.timezone().trim();
    if (!AVAILABLE_TIMEZONES.contains(timezone)) {
      throw new InvalidRequestException("Timezone must be a valid IANA timezone");
    }

    CompanyModel company = companyRepository.findBySingletonKeyTrue().orElseGet(CompanyModel::new);
    company.setLegalName(request.legalName().trim());
    company.setDisplayName(request.displayName().trim());
    company.setCurrency(request.currency());
    company.setTimezone(timezone);
    company.setContactEmail(normalizeOptional(request.contactEmail()));
    company.setContactPhone(normalizeOptional(request.contactPhone()));
    company.setContactAddress(normalizeOptional(request.contactAddress()));

    CompanyModel savedCompany = companyRepository.save(company);
    auditService.record(
        actorId, AuditAction.COMPANY_SETTINGS_UPDATED, "COMPANY", savedCompany.getId());
    return toResponse(savedCompany);
  }

  private String normalizeOptional(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private CompanySettingsResponse toResponse(CompanyModel company) {
    return new CompanySettingsResponse(
        company.getId(),
        company.getLegalName(),
        company.getDisplayName(),
        company.getCurrency(),
        company.getTimezone(),
        company.getContactEmail(),
        company.getContactPhone(),
        company.getContactAddress());
  }
}
