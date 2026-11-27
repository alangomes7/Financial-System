package br.com.financial.expense;

public record AttachmentDownload(
    String originalFilename, String contentType, long fileSize, byte[] content) {}
