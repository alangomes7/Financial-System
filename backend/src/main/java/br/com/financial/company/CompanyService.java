package br.com.financial.company;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.auth.AuthAccountModel;
import br.com.financial.auth.AuthAccountRepository;
import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.RefreshTokenRepository;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

  private static final Set<String> AVAILABLE_TIMEZONES = ZoneId.getAvailableZoneIds();

  private final CompanyRepository companyRepository;
  private final AuthAccountRepository authAccountRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final PasswordEncoder passwordEncoder;
  private final CompanyDefaultsInitializer defaultsInitializer;
  private final AuditService auditService;

  public CompanyService(
      CompanyRepository companyRepository,
      AuthAccountRepository authAccountRepository,
      RefreshTokenRepository refreshTokenRepository,
      PasswordEncoder passwordEncoder,
      CompanyDefaultsInitializer defaultsInitializer,
      AuditService auditService) {
    this.companyRepository = companyRepository;
    this.authAccountRepository = authAccountRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.passwordEncoder = passwordEncoder;
    this.defaultsInitializer = defaultsInitializer;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public CompanySettingsResponse getSettings(UUID companyId) {
    return companyRepository
        .findById(companyId)
        .map(this::toSettingsResponse)
        .orElseThrow(
            () -> new ResourceNotFoundException("Company not found with ID: " + companyId));
  }

  @Transactional
  public CompanySettingsResponse updateSettings(
      AuthenticatedPrincipal principal, CompanySettingsRequest request) {
    String timezone = validateTimezone(request.timezone());
    UUID companyId = principal.companyId();

    CompanyModel company =
        companyRepository
            .findById(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Company not found with ID: " + companyId));
    company.setLegalName(request.legalName().trim());
    company.setDisplayName(request.displayName().trim());
    company.setCurrency(request.currency());
    company.setTimezone(timezone);
    company.setContactEmail(normalizeOptional(request.contactEmail()));
    company.setContactPhone(normalizeOptional(request.contactPhone()));
    company.setContactAddress(normalizeOptional(request.contactAddress()));

    CompanyModel savedCompany = companyRepository.save(company);
    authAccountRepository
        .findByCompanyId(companyId)
        .ifPresent(
            account -> {
              account.setDisplayName(savedCompany.getDisplayName());
              authAccountRepository.save(account);
            });
    auditService.recordCompanyAction(
        principal, AuditAction.COMPANY_SETTINGS_UPDATED, "COMPANY", savedCompany.getId());
    return toSettingsResponse(savedCompany);
  }

  @Transactional(readOnly = true)
  public Page<AdminCompanyResponse> listCompanies(
      String search, Boolean active, Pageable pageable) {
    String normalizedSearch = normalizeOptional(search);
    Page<CompanyModel> page = companyRepository.searchCompanies(normalizedSearch, active, pageable);
    List<UUID> companyIds = page.getContent().stream().map(CompanyModel::getId).toList();
    Map<UUID, AuthAccountModel> accountsByCompanyId =
        companyIds.isEmpty()
            ? Map.of()
            : authAccountRepository.findAllByCompanyIdIn(companyIds).stream()
                .collect(Collectors.toMap(AuthAccountModel::getCompanyId, Function.identity()));
    return page.map(c -> toAdminResponse(c, accountsByCompanyId.get(c.getId())));
  }

  @Transactional(readOnly = true)
  public AdminCompanyResponse getCompany(UUID companyId) {
    CompanyModel company =
        companyRepository
            .findById(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Company not found with ID: " + companyId));
    AuthAccountModel account = authAccountRepository.findByCompanyId(companyId).orElse(null);
    return toAdminResponse(company, account);
  }

  @Transactional
  public AdminCompanyResponse createCompany(
      AdminCompanyCreateRequest request, AuthenticatedPrincipal admin) {
    String timezone = validateTimezone(request.timezone());
    String loginEmail = request.loginEmail().trim().toLowerCase();
    if (authAccountRepository.existsByEmailIgnoreCase(loginEmail)) {
      throw new BusinessRuleException("Login email is already in use.");
    }

    CompanyModel company = new CompanyModel();
    company.setLegalName(request.legalName().trim());
    company.setDisplayName(request.displayName().trim());
    company.setCurrency(request.currency());
    company.setTimezone(timezone);
    company.setContactEmail(normalizeOptional(request.contactEmail()));
    company.setContactPhone(normalizeOptional(request.contactPhone()));
    company.setContactAddress(normalizeOptional(request.contactAddress()));
    company.setActive(true);
    CompanyModel savedCompany = companyRepository.saveAndFlush(company);

    AuthAccountModel account =
        new AuthAccountModel(
            AccountType.COMPANY,
            savedCompany.getId(),
            savedCompany.getDisplayName(),
            loginEmail,
            passwordEncoder.encode(request.password()),
            true);
    AuthAccountModel savedAccount = authAccountRepository.saveAndFlush(account);

    defaultsInitializer.seedDefaultsForCompany(savedCompany.getId(), savedAccount.getId());
    auditService.record(
        savedCompany.getId(),
        admin.accountId(),
        admin.accountType(),
        AuditAction.COMPANY_CREATED,
        "COMPANY",
        savedCompany.getId());
    return toAdminResponse(savedCompany, savedAccount);
  }

  @Transactional
  public AdminCompanyResponse updateCompany(
      UUID companyId, AdminCompanyUpdateRequest request, AuthenticatedPrincipal admin) {
    String timezone = validateTimezone(request.timezone());
    CompanyModel company =
        companyRepository
            .findById(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Company not found with ID: " + companyId));
    AuthAccountModel account =
        authAccountRepository
            .findByCompanyId(companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Company login account not found for ID: " + companyId));

    String loginEmail = request.loginEmail().trim().toLowerCase();
    if (authAccountRepository.existsByEmailIgnoreCaseAndIdNot(loginEmail, account.getId())) {
      throw new BusinessRuleException("Login email is already in use.");
    }

    company.setLegalName(request.legalName().trim());
    company.setDisplayName(request.displayName().trim());
    company.setCurrency(request.currency());
    company.setTimezone(timezone);
    company.setContactEmail(normalizeOptional(request.contactEmail()));
    company.setContactPhone(normalizeOptional(request.contactPhone()));
    company.setContactAddress(normalizeOptional(request.contactAddress()));
    CompanyModel savedCompany = companyRepository.save(company);

    account.setDisplayName(savedCompany.getDisplayName());
    account.setEmail(loginEmail);
    AuthAccountModel savedAccount = authAccountRepository.save(account);

    auditService.record(
        savedCompany.getId(),
        admin.accountId(),
        admin.accountType(),
        AuditAction.COMPANY_UPDATED,
        "COMPANY",
        savedCompany.getId());
    return toAdminResponse(savedCompany, savedAccount);
  }

  @Transactional
  public AdminCompanyResponse activateCompany(UUID companyId, AuthenticatedPrincipal admin) {
    return setCompanyActive(companyId, true, admin);
  }

  @Transactional
  public AdminCompanyResponse deactivateCompany(UUID companyId, AuthenticatedPrincipal admin) {
    return setCompanyActive(companyId, false, admin);
  }

  @Transactional
  public void resetCompanyPassword(
      UUID companyId, AdminCompanyResetPasswordRequest request, AuthenticatedPrincipal admin) {
    CompanyModel company =
        companyRepository
            .findById(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Company not found with ID: " + companyId));
    AuthAccountModel account =
        authAccountRepository
            .findByCompanyId(companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Company login account not found for ID: " + companyId));
    account.setPasswordHash(passwordEncoder.encode(request.password()));
    authAccountRepository.save(account);
    refreshTokenRepository.revokeActiveTokensForAccount(
        account.getId(), LocalDateTime.now(ZoneOffset.UTC));
    auditService.record(
        company.getId(),
        admin.accountId(),
        admin.accountType(),
        AuditAction.COMPANY_PASSWORD_RESET,
        "COMPANY",
        company.getId());
  }

  private AdminCompanyResponse setCompanyActive(
      UUID companyId, boolean active, AuthenticatedPrincipal admin) {
    CompanyModel company =
        companyRepository
            .findById(companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Company not found with ID: " + companyId));
    AuthAccountModel account =
        authAccountRepository
            .findByCompanyId(companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Company login account not found for ID: " + companyId));

    company.setActive(active);
    company.setDeactivatedAt(active ? null : Instant.now());
    CompanyModel savedCompany = companyRepository.save(company);

    account.setActive(active);
    AuthAccountModel savedAccount = authAccountRepository.save(account);
    if (!active) {
      refreshTokenRepository.revokeActiveTokensForAccount(
          savedAccount.getId(), LocalDateTime.now(ZoneOffset.UTC));
    }

    auditService.record(
        savedCompany.getId(),
        admin.accountId(),
        admin.accountType(),
        active ? AuditAction.COMPANY_ACTIVATED : AuditAction.COMPANY_DEACTIVATED,
        "COMPANY",
        savedCompany.getId());
    return toAdminResponse(savedCompany, savedAccount);
  }

  private String validateTimezone(String rawTimezone) {
    String timezone = rawTimezone.trim();
    if (!AVAILABLE_TIMEZONES.contains(timezone)) {
      throw new InvalidRequestException("Timezone must be a valid IANA timezone");
    }
    return timezone;
  }

  private String normalizeOptional(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private CompanySettingsResponse toSettingsResponse(CompanyModel company) {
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

  private AdminCompanyResponse toAdminResponse(CompanyModel company, AuthAccountModel account) {
    return new AdminCompanyResponse(
        company.getId(),
        company.getLegalName(),
        company.getDisplayName(),
        company.getCurrency(),
        company.getTimezone(),
        company.getContactEmail(),
        company.getContactPhone(),
        company.getContactAddress(),
        account == null ? null : account.getEmail(),
        company.isActive(),
        company.getCreatedAt(),
        company.getUpdatedAt(),
        company.getDeactivatedAt());
  }
}
