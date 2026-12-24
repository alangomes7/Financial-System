package br.com.financial.pdf.design;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UpdateCompanyPdfSettingsRequest(
    String pageSize,
    String pageOrientation,
    Boolean headerEnabled,
    PdfDesignDocument headerDesign,
    Boolean footerEnabled,
    PdfDesignDocument footerDesign) {}
