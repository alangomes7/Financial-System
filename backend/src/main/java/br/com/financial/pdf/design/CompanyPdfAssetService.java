package br.com.financial.pdf.design;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.FileValidationService.ValidatedImageUpload;
import br.com.financial.storage.StorageCategory;
import br.com.financial.storage.StoredFile;
import br.com.financial.storage.TransactionalStorageCleaner;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class CompanyPdfAssetService {

  private final CompanyPdfAssetRepository repository;
  private final FileStorageService fileStorageService;
  private final FileValidationService fileValidationService;
  private final TransactionalStorageCleaner transactionalStorageCleaner;
  private final TenantAccessGuard tenantAccessGuard;

  public record AssetDownload(Resource resource, String contentType) {}

  @Transactional(readOnly = true)
  public List<PdfAssetResponse> listAssets() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    return repository.findAllByCompanyIdOrderByCreatedAtDesc(companyId).stream()
        .map(CompanyPdfAssetService::toResponse)
        .toList();
  }

  @Transactional
  public PdfAssetResponse uploadAsset(MultipartFile file) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ValidatedImageUpload validated = fileValidationService.validatePdfAssetImage(file);
    StoredFile stored =
        fileStorageService.store(
            companyId,
            StorageCategory.PDF_ASSETS,
            validated.upload().sanitizedFileName(),
            validated.upload().detectedContentType(),
            validated.upload().bytes());
    transactionalStorageCleaner.deleteOnRollback(stored.storageKey());

    CompanyPdfAsset asset = new CompanyPdfAsset();
    asset.setCompanyId(companyId);
    asset.setFileName(validated.upload().sanitizedFileName());
    asset.setStorageKey(stored.storageKey());
    asset.setContentType(stored.contentType());
    asset.setFileSize(stored.size());
    asset.setWidthPx(validated.widthPx());
    asset.setHeightPx(validated.heightPx());
    asset = repository.save(asset);
    return toResponse(asset);
  }

  @Transactional(readOnly = true)
  public AssetDownload loadAsset(UUID assetId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanyPdfAsset asset =
        repository
            .findByIdAndCompanyId(assetId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("PDF asset not found"));
    if (!fileStorageService.exists(asset.getStorageKey())) {
      throw new ResourceNotFoundException("PDF asset file not found");
    }
    return new AssetDownload(
        fileStorageService.loadAsResource(asset.getStorageKey()), asset.getContentType());
  }

  @Transactional
  public void deleteAsset(UUID assetId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanyPdfAsset asset =
        repository
            .findByIdAndCompanyId(assetId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("PDF asset not found"));
    String key = asset.getStorageKey();
    repository.delete(asset);
    transactionalStorageCleaner.deleteAfterCommit(key);
  }

  @Transactional(readOnly = true)
  public Map<String, byte[]> loadAssetBytesForCompany(UUID companyId, Collection<UUID> assetIds) {
    if (companyId == null || assetIds == null || assetIds.isEmpty()) {
      return Collections.emptyMap();
    }
    List<CompanyPdfAsset> assets = repository.findAllByCompanyIdAndIdIn(companyId, assetIds);
    Map<String, byte[]> result = new LinkedHashMap<>();
    for (CompanyPdfAsset asset : assets) {
      try {
        byte[] bytes = fileStorageService.loadAsBytes(asset.getStorageKey());
        result.put(asset.getId().toString(), bytes);
      } catch (RuntimeException ex) {
        log.warn(
            "Unable to load PDF asset bytes companyId={} assetId={}: {}",
            companyId,
            asset.getId(),
            ex.getMessage());
      }
    }
    return result;
  }

  @Transactional(readOnly = true)
  public void verifyAssetsBelongToCompany(UUID companyId, Collection<UUID> assetIds) {
    if (assetIds == null || assetIds.isEmpty()) {
      return;
    }
    Set<UUID> found =
        repository.findAllByCompanyIdAndIdIn(companyId, assetIds).stream()
            .map(CompanyPdfAsset::getId)
            .collect(Collectors.toSet());
    for (UUID id : assetIds) {
      if (!found.contains(id)) {
        throw new BadRequestException("Referenced PDF asset does not belong to this company: " + id);
      }
    }
  }

  private static PdfAssetResponse toResponse(CompanyPdfAsset asset) {
    return new PdfAssetResponse(
        asset.getId(),
        asset.getFileName(),
        asset.getContentType(),
        asset.getFileSize(),
        asset.getWidthPx(),
        asset.getHeightPx(),
        "/api/settings/pdf-design/assets/" + asset.getId(),
        asset.getCreatedAt());
  }
}
