package br.com.financial.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class CompanyServiceTest {

  private final CompanyRepository companyRepository = mock(CompanyRepository.class);
  private final AuthAccountRepository authAccountRepository = mock(AuthAccountRepository.class);
  private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
  private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
  private final CompanyDefaultsInitializer defaultsInitializer =
      mock(CompanyDefaultsInitializer.class);
  private final AuditService auditService = mock(AuditService.class);

  private final CompanyService companyService =
      new CompanyService(
          companyRepository,
          authAccountRepository,
          refreshTokenRepository,
          passwordEncoder,
          defaultsInitializer,
          auditService);

  private final UUID companyId = UUID.randomUUID();
  private final UUID companyAccountId = UUID.randomUUID();
  private final UUID adminAccountId = UUID.randomUUID();
  private final AuthenticatedPrincipal companyPrincipal =
      new AuthenticatedPrincipal(companyAccountId, AccountType.COMPANY, companyId);
  private final AuthenticatedPrincipal adminPrincipal =
      new AuthenticatedPrincipal(adminAccountId, AccountType.SYSTEM_ADMINISTRATOR, null);

  @Test
  void updatesOwnCompanySettingsNormalizesFieldsAndSyncsAccountDisplayName() {
    CompanyModel company = new CompanyModel();
    ReflectionTestUtils.setField(company, "id", companyId);
    AuthAccountModel account =
        new AuthAccountModel(
            AccountType.COMPANY, companyId, "Old Name", "empresa@example.com", "hash", true);
    ReflectionTestUtils.setField(account, "id", companyAccountId);

    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(companyRepository.save(company)).thenReturn(company);
    when(authAccountRepository.findByCompanyId(companyId)).thenReturn(Optional.of(account));

    CompanySettingsResponse response =
        companyService.updateSettings(companyPrincipal, validSettingsRequest());

    assertThat(response.id()).isEqualTo(companyId);
    assertThat(response.legalName()).isEqualTo("Example Ltd.");
    assertThat(response.displayName()).isEqualTo("Example");
    assertThat(response.timezone()).isEqualTo("America/Sao_Paulo");
    assertThat(response.contactEmail()).isNull();
    assertThat(response.contactPhone()).isNull();
    assertThat(response.contactAddress()).isNull();
    assertThat(account.getDisplayName()).isEqualTo("Example");
    verify(authAccountRepository).save(account);
    verify(auditService)
        .recordCompanyAction(
            companyPrincipal, AuditAction.COMPANY_SETTINGS_UPDATED, "COMPANY", companyId);
  }

  @Test
  void rejectsInvalidTimezoneWithoutSavingSettings() {
    CompanySettingsRequest request =
        new CompanySettingsRequest(
            "Example Ltd.", "Example", "BRL", "Not/A_Timezone", null, null, null);

    assertThatThrownBy(() -> companyService.updateSettings(companyPrincipal, request))
        .isInstanceOf(InvalidRequestException.class)
        .hasMessage("Timezone must be a valid IANA timezone");
    verifyNoInteractions(companyRepository);
    verifyNoInteractions(auditService);
  }

  @Test
  void reportsNotFoundWhenCompanySettingsMissing() {
    when(companyRepository.findById(companyId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> companyService.getSettings(companyId))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("Company not found with ID: " + companyId);
  }

  @Test
  void createsCompanyAccountSeedsDefaultsAndRecordsAdminAudit() {
    AdminCompanyCreateRequest request =
        new AdminCompanyCreateRequest(
            "  Acme Ltda  ",
            "  Acme  ",
            "BRL",
            "America/Sao_Paulo",
            "contato@acme.com",
            " ",
            null,
            "  ACME@Example.com  ",
            "CompanyStrongPass123!");

    when(authAccountRepository.existsByEmailIgnoreCase("acme@example.com")).thenReturn(false);
    when(passwordEncoder.encode("CompanyStrongPass123!")).thenReturn("encoded-pass");
    when(companyRepository.saveAndFlush(any(CompanyModel.class)))
        .thenAnswer(
            inv -> {
              CompanyModel model = inv.getArgument(0);
              ReflectionTestUtils.setField(model, "id", companyId);
              return model;
            });
    when(authAccountRepository.saveAndFlush(any(AuthAccountModel.class)))
        .thenAnswer(
            inv -> {
              AuthAccountModel model = inv.getArgument(0);
              ReflectionTestUtils.setField(model, "id", companyAccountId);
              return model;
            });

    AdminCompanyResponse response = companyService.createCompany(request, adminPrincipal);

    assertThat(response.id()).isEqualTo(companyId);
    assertThat(response.displayName()).isEqualTo("Acme");
    assertThat(response.loginEmail()).isEqualTo("acme@example.com");
    assertThat(response.active()).isTrue();
    verify(defaultsInitializer).seedDefaultsForCompany(companyId, companyAccountId);
    verify(auditService)
        .record(
            companyId,
            adminAccountId,
            AccountType.SYSTEM_ADMINISTRATOR,
            AuditAction.COMPANY_CREATED,
            "COMPANY",
            companyId);
  }

  @Test
  void rejectsDuplicateLoginEmailOnCreateAndUpdate() {
    AdminCompanyCreateRequest createRequest =
        new AdminCompanyCreateRequest(
            "Acme Ltda",
            "Acme",
            "BRL",
            "America/Sao_Paulo",
            null,
            null,
            null,
            "duplicate@example.com",
            "CompanyStrongPass123!");
    when(authAccountRepository.existsByEmailIgnoreCase("duplicate@example.com")).thenReturn(true);

    assertThatThrownBy(() -> companyService.createCompany(createRequest, adminPrincipal))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Login email is already in use.");

    CompanyModel existingCompany = new CompanyModel();
    ReflectionTestUtils.setField(existingCompany, "id", companyId);
    AuthAccountModel existingAccount =
        new AuthAccountModel(
            AccountType.COMPANY, companyId, "Acme", "acme@example.com", "hash", true);
    ReflectionTestUtils.setField(existingAccount, "id", companyAccountId);
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(existingCompany));
    when(authAccountRepository.findByCompanyId(companyId)).thenReturn(Optional.of(existingAccount));
    when(authAccountRepository.existsByEmailIgnoreCaseAndIdNot(
            "taken@example.com", companyAccountId))
        .thenReturn(true);

    AdminCompanyUpdateRequest updateRequest =
        new AdminCompanyUpdateRequest(
            "Acme Ltda", "Acme", "BRL", "America/Sao_Paulo", null, null, null, "taken@example.com");
    assertThatThrownBy(() -> companyService.updateCompany(companyId, updateRequest, adminPrincipal))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Login email is already in use.");
  }

  @Test
  void deactivatingAndResettingCompanyPasswordRevokesActiveTokens() {
    CompanyModel company = new CompanyModel();
    ReflectionTestUtils.setField(company, "id", companyId);
    company.setActive(true);
    AuthAccountModel account =
        new AuthAccountModel(
            AccountType.COMPANY, companyId, "Acme", "acme@example.com", "old-hash", true);
    ReflectionTestUtils.setField(account, "id", companyAccountId);

    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(authAccountRepository.findByCompanyId(companyId)).thenReturn(Optional.of(account));
    when(companyRepository.save(company)).thenReturn(company);
    when(authAccountRepository.save(account)).thenReturn(account);
    when(passwordEncoder.encode("NewCompanyPass123!")).thenReturn("new-hash");

    AdminCompanyResponse deactivated = companyService.deactivateCompany(companyId, adminPrincipal);
    assertThat(deactivated.active()).isFalse();
    assertThat(deactivated.deactivatedAt()).isNotNull();
    assertThat(account.isActive()).isFalse();

    companyService.resetCompanyPassword(
        companyId, new AdminCompanyResetPasswordRequest("NewCompanyPass123!"), adminPrincipal);
    assertThat(account.getPasswordHash()).isEqualTo("new-hash");
    verify(refreshTokenRepository, org.mockito.Mockito.times(2))
        .revokeActiveTokensForAccount(eq(companyAccountId), any(LocalDateTime.class));
  }

  private CompanySettingsRequest validSettingsRequest() {
    return new CompanySettingsRequest(
        " Example Ltd. ", " Example ", "BRL", " America/Sao_Paulo ", " ", " ", " ");
  }
}
