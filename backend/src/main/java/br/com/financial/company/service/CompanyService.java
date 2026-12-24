package br.com.financial.company.service;

import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.common.validation.CtfValidator;
import br.com.financial.common.validation.TaxIdentifierValidator;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.company.dto.ResetCompanyCredentialsRequest;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.entity.CompanyStatus;
import br.com.financial.company.mapper.CompanyMapper;
import br.com.financial.company.repository.CompanyAccountRepository;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.security.TenantAccessGuard;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class CompanyService {

  private final CompanyRepository companyRepository;
  private final CompanyAccountRepository companyAccountRepository;
  private final SystemAdminRepository systemAdminRepository;
  private final CompanyMapper companyMapper;
  private final PasswordEncoder passwordEncoder;
  private final TenantAccessGuard tenantAccessGuard;

  @Transactional
  public CompanyResponse createCompany(CreateCompanyRequest request) {
    IdentificationResult identification =
        resolveIdentification(
            request.taxIdentifier(), request.cnpj(), request.cpf(), request.ctfNumber());
    String companyEmail = normalizeEmail(request.email());
    String accountEmail = normalizeEmail(request.accountEmail());

    if (companyRepository.existsByTaxIdentifier(identification.primaryTaxIdentifier())) {
      throw new ConflictException("A company with this tax identifier already exists");
    }
    if (companyAccountRepository.existsByEmailIgnoreCase(accountEmail)
        || systemAdminRepository.existsByEmailIgnoreCase(accountEmail)) {
      throw new ConflictException("An account with this email already exists");
    }

    Company company = new Company();
    company.setTaxIdentifier(identification.primaryTaxIdentifier());
    company.setCnpj(identification.cnpj());
    company.setCpf(identification.cpf());
    company.setCtfNumber(identification.ctfNumber());
    company.setName(request.name().trim());
    company.setEmail(companyEmail);
    company.setPhone(trimToNull(request.phone()));
    company.setAddress(companyMapper.toAddress(request.address()));
    company.setStatus(CompanyStatus.ACTIVE);
    company = companyRepository.save(company);

    CompanyAccount account = new CompanyAccount();
    account.setCompany(company);
    account.setEmail(accountEmail);
    account.setPasswordHash(passwordEncoder.encode(request.accountPassword()));
    account.setEnabled(true);
    account = companyAccountRepository.save(account);

    return companyMapper.toResponse(company, account);
  }

  @Transactional(readOnly = true)
  public List<CompanyResponse> listCompanies(CompanyStatus status) {
    List<Company> companies =
        status == null
            ? companyRepository.findAllByOrderByCreatedAtDesc()
            : companyRepository.findByStatusOrderByCreatedAtDesc(status);
    if (companies.isEmpty()) {
      return List.of();
    }

    List<UUID> companyIds = companies.stream().map(Company::getId).toList();
    Map<UUID, CompanyAccount> accountsByCompanyId =
        companyAccountRepository.findAllByCompanyIdIn(companyIds).stream()
            .collect(
                Collectors.toMap(
                    account -> account.getCompany().getId(), Function.identity()));

    return companies.stream()
        .map(company -> companyMapper.toResponse(company, accountsByCompanyId.get(company.getId())))
        .toList();
  }

  @Transactional(readOnly = true)
  public CompanyResponse getCompany(UUID id) {
    Company company = findCompanyById(id);
    CompanyAccount account = companyAccountRepository.findByCompanyId(id).orElse(null);
    return companyMapper.toResponse(company, account);
  }

  @Transactional(readOnly = true)
  public CompanyResponse getCurrentCompany() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    return getCompany(companyId);
  }

  @Transactional
  public CompanyResponse updateCurrentCompany(UpdateCompanyRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    return updateCompany(companyId, request);
  }

  @Transactional
  public CompanyResponse updateCompany(UUID id, UpdateCompanyRequest request) {
    Company company = findCompanyById(id);
    IdentificationResult identification =
        resolveIdentification(
            request.taxIdentifier(), request.cnpj(), request.cpf(), request.ctfNumber());

    if (companyRepository.existsByTaxIdentifierAndIdNot(
        identification.primaryTaxIdentifier(), id)) {
      throw new ConflictException("A company with this tax identifier already exists");
    }

    company.setTaxIdentifier(identification.primaryTaxIdentifier());
    company.setCnpj(identification.cnpj());
    company.setCpf(identification.cpf());
    company.setCtfNumber(identification.ctfNumber());
    company.setName(request.name().trim());
    company.setLegalName(trimToNull(request.legalName()));
    company.setEmail(normalizeEmail(request.email()));
    company.setPhone(trimToNull(request.phone()));
    company.setWhatsapp(trimToNull(request.whatsapp()));
    company.setWebsite(trimToNull(request.website()));
    company.setAdditionalInformation(trimToNull(request.additionalInformation()));
    company.setAddress(companyMapper.toAddress(request.address()));
    company = companyRepository.save(company);

    CompanyAccount account = companyAccountRepository.findByCompanyId(id).orElse(null);
    return companyMapper.toResponse(company, account);
  }

  @Transactional
  public CompanyResponse resetCompanyCredentials(
      UUID id, ResetCompanyCredentialsRequest request) {
    Company company = findCompanyById(id);
    CompanyAccount account =
        companyAccountRepository
            .findByCompanyId(id)
            .orElseThrow(() -> new ResourceNotFoundException("Company account not found"));

    String newEmail = normalizeEmail(request.accountEmail());
    if (companyAccountRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, account.getId())
        || systemAdminRepository.existsByEmailIgnoreCase(newEmail)) {
      throw new ConflictException("An account with this email already exists");
    }

    account.setEmail(newEmail);
    if (request.accountPassword() != null) {
      if (!StringUtils.hasText(request.accountPassword())) {
        throw new BadRequestException("Account password must not be blank");
      }
      account.setPasswordHash(passwordEncoder.encode(request.accountPassword()));
    }

    account = companyAccountRepository.save(account);
    return companyMapper.toResponse(company, account);
  }

  @Transactional
  public CompanyResponse activateCompany(UUID id) {
    return setCompanyActivation(id, CompanyStatus.ACTIVE, true);
  }

  @Transactional
  public CompanyResponse deactivateCompany(UUID id) {
    return setCompanyActivation(id, CompanyStatus.INACTIVE, false);
  }

  private CompanyResponse setCompanyActivation(
      UUID id, CompanyStatus targetStatus, boolean accountEnabled) {
    Company company = findCompanyById(id);
    company.setStatus(targetStatus);
    company = companyRepository.save(company);

    CompanyAccount account = companyAccountRepository.findByCompanyId(id).orElse(null);
    if (account != null) {
      account.setEnabled(accountEnabled);
      account = companyAccountRepository.save(account);
    }

    return companyMapper.toResponse(company, account);
  }

  private Company findCompanyById(UUID id) {
    return companyRepository
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
  }

  private IdentificationResult resolveIdentification(
      String rawTaxId, String rawCnpj, String rawCpf, String rawCtf) {
    String cnpj = null;
    if (StringUtils.hasText(rawCnpj)) {
      if (!TaxIdentifierValidator.isValidCnpjOnly(rawCnpj)) {
        throw new BadRequestException("Invalid CNPJ");
      }
      cnpj = TaxIdentifierValidator.normalize(rawCnpj);
    }

    String cpf = null;
    if (StringUtils.hasText(rawCpf)) {
      if (!TaxIdentifierValidator.isValidCpfOnly(rawCpf)) {
        throw new BadRequestException("Invalid CPF");
      }
      cpf = TaxIdentifierValidator.normalize(rawCpf);
    }

    String ctfNumber = null;
    if (StringUtils.hasText(rawCtf)) {
      if (!CtfValidator.isValidNonBlank(rawCtf)) {
        throw new BadRequestException("Invalid CTF registration number");
      }
      ctfNumber = CtfValidator.normalize(rawCtf);
    }

    if (cnpj == null && cpf == null) {
      if (!StringUtils.hasText(rawTaxId) || !TaxIdentifierValidator.isValid(rawTaxId)) {
        throw new BadRequestException("A valid CNPJ or CPF is required");
      }
      String normalizedTaxId = TaxIdentifierValidator.normalize(rawTaxId);
      if (normalizedTaxId.length() == 14) {
        cnpj = normalizedTaxId;
      } else if (normalizedTaxId.length() == 11) {
        cpf = normalizedTaxId;
      }
    }

    String primaryTaxIdentifier = cnpj != null ? cnpj : cpf;
    return new IdentificationResult(primaryTaxIdentifier, cnpj, cpf, ctfNumber);
  }

  private static String normalizeEmail(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }

  private record IdentificationResult(
      String primaryTaxIdentifier, String cnpj, String cpf, String ctfNumber) {}
}
