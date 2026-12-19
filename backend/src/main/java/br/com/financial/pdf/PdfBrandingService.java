package br.com.financial.pdf;

import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import br.com.financial.storage.FileStorageService;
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
    return PdfBrandingTheme.resolve(
        settings.getBrandPrimaryColor(),
        settings.getBrandSecondaryColor(),
        settings.getBrandAccentColor(),
        logoBytes);
  }
}
