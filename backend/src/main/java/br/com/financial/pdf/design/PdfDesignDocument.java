package br.com.financial.pdf.design;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PdfDesignDocument(
    Integer version,
    Float width,
    Float height,
    Float marginTop,
    Float marginRight,
    Float marginBottom,
    Float marginLeft,
    String backgroundColor,
    Float backgroundOpacity,
    String borderTopColor,
    Float borderTopWidth,
    String borderBottomColor,
    Float borderBottomWidth,
    Boolean showGrid,
    Float gridSize,
    List<PdfCanvasElement> elements) {}
