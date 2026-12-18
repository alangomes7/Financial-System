package br.com.financial.storage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.Resource;

public interface FileStorageService {

  record StoredObjectInfo(String storageKey, Instant lastModified) {}

  StoredFile store(
      UUID companyId,
      StorageCategory category,
      String originalFileName,
      String contentType,
      byte[] content);

  Resource loadAsResource(String storageKey);

  byte[] loadAsBytes(String storageKey);

  boolean delete(String storageKey);

  boolean exists(String storageKey);

  List<StoredObjectInfo> listObjectsOlderThan(Instant cutoff);
}
