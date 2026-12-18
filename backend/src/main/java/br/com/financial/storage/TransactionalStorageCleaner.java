package br.com.financial.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class TransactionalStorageCleaner {

  private final FileStorageService fileStorageService;

  public void deleteAfterCommit(String storageKey) {
    if (!StringUtils.hasText(storageKey)) {
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              fileStorageService.delete(storageKey);
            }
          });
    } else {
      fileStorageService.delete(storageKey);
    }
  }

  public void deleteOnRollback(String storageKey) {
    if (!StringUtils.hasText(storageKey)) {
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
              if (status != TransactionSynchronization.STATUS_COMMITTED) {
                fileStorageService.delete(storageKey);
              }
            }
          });
    }
  }
}
