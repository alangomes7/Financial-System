package br.com.financial.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CompanyServiceTest {

  private final CompanyRepository companyRepository = mock(CompanyRepository.class);
  private final AuditService auditService = mock(AuditService.class);
  private final CompanyService companyService = new CompanyService(companyRepository, auditService);
  private final UUID actorId = UUID.randomUUID();

  @Test
  void createsCompanySettingsAndNormalizesOptionalContactFields() {
    when(companyRepository.save(org.mockito.ArgumentMatchers.any(CompanyModel.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    CompanySettingsResponse response = companyService.updateSettings(validRequest(), actorId);

    assertThat(response.legalName()).isEqualTo("Example Ltd.");
    assertThat(response.timezone()).isEqualTo("America/Sao_Paulo");
    assertThat(response.contactEmail()).isNull();
    assertThat(response.contactPhone()).isNull();
    assertThat(response.contactAddress()).isNull();
    verify(companyRepository).save(org.mockito.ArgumentMatchers.any(CompanyModel.class));
    verify(auditService)
        .record(
            org.mockito.ArgumentMatchers.eq(actorId),
            org.mockito.ArgumentMatchers.eq(AuditAction.COMPANY_SETTINGS_UPDATED),
            org.mockito.ArgumentMatchers.eq("COMPANY"),
            org.mockito.ArgumentMatchers.any());
  }

  @Test
  void updatesExistingCompanySettings() {
    CompanyModel company = new CompanyModel();
    when(companyRepository.findBySingletonKeyTrue()).thenReturn(Optional.of(company));
    when(companyRepository.save(company)).thenReturn(company);

    CompanySettingsResponse response = companyService.updateSettings(validRequest(), actorId);

    assertThat(response.displayName()).isEqualTo("Example");
    verify(companyRepository).save(company);
    verify(auditService)
        .record(actorId, AuditAction.COMPANY_SETTINGS_UPDATED, "COMPANY", company.getId());
  }

  @Test
  void rejectsInvalidTimezoneWithoutSavingSettings() {
    CompanySettingsRequest request =
        new CompanySettingsRequest(
            "Example Ltd.", "Example", "BRL", "Not/A_Timezone", null, null, null);

    assertThatThrownBy(() -> companyService.updateSettings(request, actorId))
        .isInstanceOf(InvalidRequestException.class)
        .hasMessage("Timezone must be a valid IANA timezone");
    verifyNoInteractions(companyRepository);
    verifyNoInteractions(auditService);
  }

  @Test
  void reportsNotFoundWhenSettingsHaveNotBeenConfigured() {
    when(companyRepository.findBySingletonKeyTrue()).thenReturn(Optional.empty());

    assertThatThrownBy(companyService::getSettings)
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("Company settings have not been configured");
  }

  private CompanySettingsRequest validRequest() {
    return new CompanySettingsRequest(
        " Example Ltd. ", " Example ", "BRL", " America/Sao_Paulo ", " ", " ", " ");
  }
}
