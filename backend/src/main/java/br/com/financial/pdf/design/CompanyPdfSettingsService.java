package br.com.financial.pdf.design;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import br.com.financial.storage.FileStorageService;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class CompanyPdfSettingsService {

  private static final ObjectMapper MAPPER = JsonMapper.builder().build();

  private final CompanyPdfSettingsRepository repository;
  private final CompanyRepository companyRepository;
  private final CompanySettingsService companySettingsService;
  private final CompanyPdfAssetService companyPdfAssetService;
  private final FileStorageService fileStorageService;
  private final TenantAccessGuard tenantAccessGuard;

  @Transactional(readOnly = true)
  public CompanyPdfSettingsResponse getCurrentPdfSettings() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    return resolveForCompany(companyId);
  }

  @Transactional(readOnly = true)
  public CompanyPdfSettingsResponse resolveForCompany(UUID companyId) {
    return repository
        .findByCompanyId(companyId)
        .map(this::toResponse)
        .orElseGet(
            () ->
                new CompanyPdfSettingsResponse(
                    null,
                    companyId,
                    "A4",
                    "PORTRAIT",
                    true,
                    DefaultPdfDesigns.defaultHeader(),
                    true,
                    DefaultPdfDesigns.defaultFooter(),
                    false,
                    null));
  }

  @Transactional
  public CompanyPdfSettingsResponse updateCurrentPdfSettings(
      UpdateCompanyPdfSettingsRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    PdfDesignValidator.validateSettings(request);
    Set<UUID> referencedAssets =
        PdfDesignValidator.extractAssetIds(request.headerDesign(), request.footerDesign());
    companyPdfAssetService.verifyAssetsBelongToCompany(companyId, referencedAssets);

    CompanyPdfSettings settings =
        repository
            .findByCompanyId(companyId)
            .orElseGet(
                () -> {
                  CompanyPdfSettings created = new CompanyPdfSettings();
                  created.setCompanyId(companyId);
                  return created;
                });

    if (StringUtils.hasText(request.pageSize())) {
      settings.setPageSize(request.pageSize().trim().toUpperCase());
    }
    if (StringUtils.hasText(request.pageOrientation())) {
      settings.setPageOrientation(request.pageOrientation().trim().toUpperCase());
    }
    if (request.headerEnabled() != null) {
      settings.setHeaderEnabled(request.headerEnabled());
    }
    if (request.headerDesign() != null) {
      settings.setHeaderDesignJson(serialize(request.headerDesign()));
    }
    if (request.footerEnabled() != null) {
      settings.setFooterEnabled(request.footerEnabled());
    }
    if (request.footerDesign() != null) {
      settings.setFooterDesignJson(serialize(request.footerDesign()));
    }

    settings = repository.save(settings);
    return toResponse(settings);
  }

  @Transactional
  public CompanyPdfSettingsResponse resetCurrentPdfSettings() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanyPdfSettings settings =
        repository
            .findByCompanyId(companyId)
            .orElseGet(
                () -> {
                  CompanyPdfSettings created = new CompanyPdfSettings();
                  created.setCompanyId(companyId);
                  return created;
                });
    settings.setPageSize("A4");
    settings.setPageOrientation("PORTRAIT");
    settings.setHeaderEnabled(true);
    settings.setHeaderDesignJson(null);
    settings.setFooterEnabled(true);
    settings.setFooterDesignJson(null);
    settings = repository.save(settings);
    return toResponse(settings);
  }

  @Transactional(readOnly = true)
  public byte[] generatePreviewPdf(UpdateCompanyPdfSettingsRequest draft) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    if (draft != null) {
      PdfDesignValidator.validateSettings(draft);
    }
    Company company =
        companyRepository
            .findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    byte[] logoBytes = loadLogoBytes(companyId, settings);
    ZoneId zoneId = resolveZone(settings);

    UpdateCompanyPdfSettingsRequest effectiveDraft =
        draft != null
            ? draft
            : new UpdateCompanyPdfSettingsRequest(
                "A4",
                "PORTRAIT",
                true,
                DefaultPdfDesigns.defaultHeader(),
                true,
                DefaultPdfDesigns.defaultFooter());

    Set<UUID> referencedAssets =
        PdfDesignValidator.extractAssetIds(
            effectiveDraft.headerDesign(), effectiveDraft.footerDesign());
    Map<String, byte[]> assetBytes =
        companyPdfAssetService.loadAssetBytesForCompany(companyId, referencedAssets);

    return PdfDesignRenderer.generatePreviewPdf(
        company, logoBytes, assetBytes, effectiveDraft, zoneId);
  }

  private byte[] loadLogoBytes(UUID companyId, CompanySettings settings) {
    if (!StringUtils.hasText(settings.getLogoStorageKey())) {
      return null;
    }
    try {
      return fileStorageService.loadAsBytes(settings.getLogoStorageKey());
    } catch (RuntimeException ex) {
      log.warn("Unable to load logo for PDF preview companyId={}: {}", companyId, ex.getMessage());
      return null;
    }
  }

  private ZoneId resolveZone(CompanySettings settings) {
    try {
      return StringUtils.hasText(settings.getTimezone())
          ? ZoneId.of(settings.getTimezone())
          : ZoneId.of("America/Sao_Paulo");
    } catch (RuntimeException ex) {
      return ZoneId.of("America/Sao_Paulo");
    }
  }

  private CompanyPdfSettingsResponse toResponse(CompanyPdfSettings entity) {
    boolean customized =
        StringUtils.hasText(entity.getHeaderDesignJson())
            || StringUtils.hasText(entity.getFooterDesignJson());
    PdfDesignDocument header =
        StringUtils.hasText(entity.getHeaderDesignJson())
            ? deserialize(entity.getHeaderDesignJson(), DefaultPdfDesigns.defaultHeader())
            : DefaultPdfDesigns.defaultHeader();
    PdfDesignDocument footer =
        StringUtils.hasText(entity.getFooterDesignJson())
            ? deserialize(entity.getFooterDesignJson(), DefaultPdfDesigns.defaultFooter())
            : DefaultPdfDesigns.defaultFooter();
    return new CompanyPdfSettingsResponse(
        entity.getId(),
        entity.getCompanyId(),
        entity.getPageSize(),
        entity.getPageOrientation(),
        entity.isHeaderEnabled(),
        header,
        entity.isFooterEnabled(),
        footer,
        customized,
        entity.getUpdatedAt());
  }

  private static String serialize(PdfDesignDocument doc) {
    try {
      return MAPPER.writeValueAsString(doc);
    } catch (Exception ex) {
      throw new BadRequestException("Failed to serialize PDF design JSON");
    }
  }

  private static PdfDesignDocument deserialize(String json, PdfDesignDocument fallback) {
    try {
      PdfDesignDocument doc = MAPPER.readValue(json, PdfDesignDocument.class);
      if (doc == null || doc.version() == null || doc.version() < 2 || doc.elements() == null) {
        log.info("Upgrading legacy v1 PDF design JSON to v2 default canvas");
        return fallback;
      }
      return doc;
    } catch (Exception ex) {
      log.warn("Invalid stored PDF design JSON; falling back to default: {}", ex.getMessage());
      return fallback;
    }
  }
}
