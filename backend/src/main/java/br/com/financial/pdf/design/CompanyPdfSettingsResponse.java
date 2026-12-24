package br.com.financial.pdf.design;

import java.time.Instant;
import java.util.UUID;

public record CompanyPdfSettingsResponse(
    UUID id,
    UUID companyId,
    String pageSize,
    String pageOrientation,
    boolean headerEnabled,
    PdfDesignDocument headerDesign,
    boolean footerEnabled,
    PdfDesignDocument footerDesign,
    boolean customized,
    Instant updatedAt) {}
