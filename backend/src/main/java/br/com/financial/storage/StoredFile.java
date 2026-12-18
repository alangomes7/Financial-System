package br.com.financial.storage;

public record StoredFile(
    String storageKey, String originalFileName, String contentType, long size, String sha256) {}
