package br.com.financial.expense;

import java.util.UUID;

public interface AttachmentStorage {

  void store(UUID companyId, String storageKey, byte[] content);

  byte[] load(UUID companyId, String storageKey);

  void delete(UUID companyId, String storageKey);
}
