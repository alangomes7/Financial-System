package br.com.financial.expense;

public interface AttachmentStorage {

  void store(String storageKey, byte[] content);

  byte[] load(String storageKey);

  void delete(String storageKey);
}
