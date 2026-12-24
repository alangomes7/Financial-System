package br.com.financial.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.pdf.design.CompanyPdfAssetRepository;
import br.com.financial.pdf.design.CompanyPdfAssetService;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.TransactionalStorageCleaner;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PdfDesignTenantIsolationTest {

  @Test
  void shouldPreventCrossTenantAssetReadDeleteAndDesignReference() {
    CompanyPdfAssetRepository repo = mock(CompanyPdfAssetRepository.class);
    FileStorageService storage = mock(FileStorageService.class);
    FileValidationService validator = mock(FileValidationService.class);
    TransactionalStorageCleaner cleaner = mock(TransactionalStorageCleaner.class);
    TenantAccessGuard guard = mock(TenantAccessGuard.class);

    CompanyPdfAssetService service =
        new CompanyPdfAssetService(repo, storage, validator, cleaner, guard);

    UUID companyB = UUID.randomUUID();
    UUID companyAAssetId = UUID.randomUUID();

    when(guard.requireTenantId()).thenReturn(companyB);
    when(repo.findByIdAndCompanyId(companyAAssetId, companyB)).thenReturn(Optional.empty());
    when(repo.findAllByCompanyIdAndIdIn(companyB, List.of(companyAAssetId))).thenReturn(List.of());

    assertThatThrownBy(() -> service.loadAsset(companyAAssetId))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.deleteAsset(companyAAssetId))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(
            () -> service.verifyAssetsBelongToCompany(companyB, List.of(companyAAssetId)))
        .isInstanceOf(BadRequestException.class);
    assertThat(service.loadAssetBytesForCompany(companyB, List.of(companyAAssetId))).isEmpty();
  }
}
