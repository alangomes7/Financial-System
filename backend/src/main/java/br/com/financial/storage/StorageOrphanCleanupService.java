package br.com.financial.storage;

import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.pdf.design.CompanyPdfAssetRepository;
import br.com.financial.settings.repository.CompanySettingsRepository;
import br.com.financial.storage.FileStorageService.StoredObjectInfo;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StorageOrphanCleanupService {

  private final FileStorageService fileStorageService;
  private final CustomerRepository customerRepository;
  private final CompanySettingsRepository companySettingsRepository;
  private final CompanyPdfAssetRepository companyPdfAssetRepository;
  private final StorageProperties storageProperties;
  private final Clock clock;

  @Scheduled(fixedDelayString = "${app.storage.orphan-cleanup-interval-ms:86400000}")
  @Transactional(readOnly = true)
  public void scheduledCleanup() {
    if (!storageProperties.isOrphanCleanupEnabled()) {
      return;
    }
    Duration grace = Duration.ofHours(Math.max(1L, storageProperties.getOrphanGracePeriodHours()));
    int deleted = cleanupOrphanedFiles(grace);
    if (deleted > 0) {
      log.info("Storage orphan cleanup removed {} unreferenced files", deleted);
    }
  }

  @Transactional(readOnly = true)
  public int cleanupOrphanedFiles(Duration gracePeriod) {
    Instant cutoff = Instant.now(clock).minus(gracePeriod);
    List<StoredObjectInfo> candidates = fileStorageService.listObjectsOlderThan(cutoff);
    if (candidates.isEmpty()) {
      return 0;
    }

    Set<String> referencedKeys = new HashSet<>();
    referencedKeys.addAll(customerRepository.findAllPhotoStorageKeys());
    referencedKeys.addAll(companySettingsRepository.findAllLogoStorageKeys());
    referencedKeys.addAll(companyPdfAssetRepository.findAllStorageKeys());

    int deleted = 0;
    for (StoredObjectInfo objectInfo : candidates) {
      if (!referencedKeys.contains(objectInfo.storageKey())) {
        if (fileStorageService.delete(objectInfo.storageKey())) {
          deleted++;
        }
      }
    }
    return deleted;
  }
}
