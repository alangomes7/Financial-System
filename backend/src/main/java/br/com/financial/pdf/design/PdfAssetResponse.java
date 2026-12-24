package br.com.financial.pdf.design;

import java.time.Instant;
import java.util.UUID;

public record PdfAssetResponse(
    UUID id,
    String fileName,
    String contentType,
    long fileSize,
    Integer widthPx,
    Integer heightPx,
    String url,
    Instant createdAt) {}
