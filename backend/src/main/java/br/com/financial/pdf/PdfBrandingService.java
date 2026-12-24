package br.com.financial.pdf;

import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.pdf.design.CompanyPdfAssetService;
import br.com.financial.pdf.design.CompanyPdfSettingsResponse;
import br.com.financial.pdf.design.CompanyPdfSettingsService;
import br.com.financial.pdf.design.PdfDesignValidator;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import br.com.financial.storage.FileStorageService;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class PdfBrandingService {

  private final CompanySettingsService companySettingsService;
  private final CompanyPdfSettingsService companyPdfSettingsService;
  private final CompanyPdfAssetService companyPdfAssetService;
  private final CompanyRepository companyRepository;
  private final FileStorageService fileStorageService;

  public PdfBrandingTheme resolveTheme(UUID companyId) {
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    byte[] logoBytes = null;
    if (StringUtils.hasText(settings.getLogoStorageKey())) {
      try {
        logoBytes = fileStorageService.loadAsBytes(settings.getLogoStorageKey());
      } catch (RuntimeException ex) {
        log.warn(
            "Unable to load branding logo for companyId={} key={}: {}",
            companyId,
            settings.getLogoStorageKey(),
            ex.getMessage());
      }
    }
    PdfBrandingTheme theme =
        PdfBrandingTheme.resolve(
            settings.getBrandPrimaryColor(),
            settings.getBrandSecondaryColor(),
            settings.getBrandAccentColor(),
            logoBytes);
    try {
      CompanyPdfSettingsResponse pdfSettings = companyPdfSettingsService.resolveForCompany(companyId);
      Company company = companyRepository.findById(companyId).orElse(null);
      Set<UUID> assetIds =
          PdfDesignValidator.extractAssetIds(
              pdfSettings.headerDesign(), pdfSettings.footerDesign());
      Map<String, byte[]> assetBytes =
          companyPdfAssetService.loadAssetBytesForCompany(companyId, assetIds);
      theme.withPdfDesign(pdfSettings, company, assetBytes);
    } catch (RuntimeException ex) {
      log.warn("Unable to load custom PDF design for companyId={}: {}", companyId, ex.getMessage());
    }
    return theme;
  }
}
