package br.com.financial.settings.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.dto.CompanySettingsResponse;
import br.com.financial.settings.dto.UpdateCompanyBrandingRequest;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.repository.CompanySettingsRepository;
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.FileValidationService.ValidatedUpload;
import br.com.financial.storage.StorageCategory;
import br.com.financial.storage.StoredFile;
import br.com.financial.storage.TransactionalStorageCleaner;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class CompanySettingsService {

  private static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");

  private final CompanySettingsRepository companySettingsRepository;
  private final TenantAccessGuard tenantAccessGuard;
  private final FileStorageService fileStorageService;
  private final FileValidationService fileValidationService;
  private final TransactionalStorageCleaner transactionalStorageCleaner;

  public record CompanyLogoDownload(Resource resource, String contentType) {}

  @Transactional
  public CompanySettingsResponse getCurrentSettings() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanySettings settings = getOrCreateDefaults(companyId);
    return toResponse(settings);
  }

  @Transactional
  public CompanySettingsResponse updateCurrentSettings(UpdateCompanySettingsRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ZoneId zoneId = parseZoneId(request.timezone());

    CompanySettings settings = getOrCreateDefaults(companyId);
    settings.setTimezone(zoneId.getId());

    settings = companySettingsRepository.save(settings);
    return toResponse(settings);
  }

  @Transactional
  public CompanySettingsResponse updateCurrentBranding(UpdateCompanyBrandingRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanySettings settings = getOrCreateDefaults(companyId);
    settings.setBrandPrimaryColor(normalizeHexColor(request.brandPrimaryColor(), "primary"));
    settings.setBrandSecondaryColor(normalizeHexColor(request.brandSecondaryColor(), "secondary"));
    settings.setBrandAccentColor(normalizeHexColor(request.brandAccentColor(), "accent"));
    if (request.logoWidthPt() != null) {
      if (Float.isNaN(request.logoWidthPt())
          || request.logoWidthPt() < 16f
          || request.logoWidthPt() > 300f) {
        throw new BadRequestException("Logo width must be between 16 and 300 pt");
      }
      settings.setLogoWidthPt(request.logoWidthPt());
    }
    if (request.logoHeightPt() != null) {
      if (Float.isNaN(request.logoHeightPt())
          || request.logoHeightPt() < 12f
          || request.logoHeightPt() > 200f) {
        throw new BadRequestException("Logo height must be between 12 and 200 pt");
      }
      settings.setLogoHeightPt(request.logoHeightPt());
    }
    settings = companySettingsRepository.save(settings);
    return toResponse(settings);
  }

  @Transactional
  public CompanySettingsResponse uploadCompanyLogo(MultipartFile file) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ValidatedUpload validated = fileValidationService.validateCompanyLogo(file);
    CompanySettings settings = getOrCreateDefaults(companyId);
    String previousKey = settings.getLogoStorageKey();

    StoredFile stored =
        fileStorageService.store(
            companyId,
            StorageCategory.COMPANY_LOGOS,
            validated.sanitizedFileName(),
            validated.detectedContentType(),
            validated.bytes());
    transactionalStorageCleaner.deleteOnRollback(stored.storageKey());

    settings.setLogoStorageKey(stored.storageKey());
    settings.setLogoContentType(stored.contentType());
    settings = companySettingsRepository.save(settings);

    if (StringUtils.hasText(previousKey) && !previousKey.equals(stored.storageKey())) {
      transactionalStorageCleaner.deleteAfterCommit(previousKey);
    }
    return toResponse(settings);
  }

  @Transactional(readOnly = true)
  public CompanyLogoDownload loadCompanyLogo() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanySettings settings =
        companySettingsRepository
            .findByCompanyId(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company logo not configured"));
    if (!StringUtils.hasText(settings.getLogoStorageKey())
        || !fileStorageService.exists(settings.getLogoStorageKey())) {
      throw new ResourceNotFoundException("Company logo not configured");
    }
    String contentType =
        StringUtils.hasText(settings.getLogoContentType())
            ? settings.getLogoContentType()
            : "image/png";
    return new CompanyLogoDownload(
        fileStorageService.loadAsResource(settings.getLogoStorageKey()), contentType);
  }

  @Transactional
  public CompanySettingsResponse deleteCompanyLogo() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanySettings settings = getOrCreateDefaults(companyId);
    String previousKey = settings.getLogoStorageKey();
    settings.setLogoStorageKey(null);
    settings.setLogoContentType(null);
    settings = companySettingsRepository.save(settings);
    if (StringUtils.hasText(previousKey)) {
      transactionalStorageCleaner.deleteAfterCommit(previousKey);
    }
    return toResponse(settings);
  }

  @Transactional(readOnly = true)
  public CompanySettings resolveSettingsOrDefault(UUID companyId) {
    return companySettingsRepository
        .findByCompanyId(companyId)
        .orElseGet(() -> defaultEntity(companyId));
  }

  public ZoneId resolveZoneId(CompanySettings settings) {
    return parseZoneId(settings.getTimezone());
  }

  private CompanySettings getOrCreateDefaults(UUID companyId) {
    return companySettingsRepository
        .findByCompanyId(companyId)
        .orElseGet(() -> companySettingsRepository.save(defaultEntity(companyId)));
  }

  private static CompanySettings defaultEntity(UUID companyId) {
    CompanySettings settings = new CompanySettings();
    settings.setCompanyId(companyId);
    return settings;
  }

  private static ZoneId parseZoneId(String rawTimezone) {
    try {
      return ZoneId.of(rawTimezone.trim());
    } catch (DateTimeException ex) {
      throw new BadRequestException("Invalid timezone identifier: " + rawTimezone);
    }
  }

  private static String normalizeHexColor(String raw, String fieldLabel) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    String trimmed = raw.trim();
    if (!HEX_COLOR_PATTERN.matcher(trimmed).matches()) {
      throw new BadRequestException(
          "Invalid " + fieldLabel + " brand color; expected #RRGGBB hex format");
    }
    return trimmed.toUpperCase(Locale.ROOT);
  }

  private static CompanySettingsResponse toResponse(CompanySettings settings) {
    boolean hasLogo = StringUtils.hasText(settings.getLogoStorageKey());
    return new CompanySettingsResponse(
        settings.getId(),
        settings.getCompanyId(),
        settings.getTimezone(),
        hasLogo,
        hasLogo ? "/api/settings/branding/logo" : null,
        settings.getBrandPrimaryColor(),
        settings.getBrandSecondaryColor(),
        settings.getBrandAccentColor(),
        settings.getLogoWidthPt(),
        settings.getLogoHeightPt(),
        settings.getCreatedAt(),
        settings.getUpdatedAt());
  }
}
