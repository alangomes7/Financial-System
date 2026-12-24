package br.com.financial.pdf.design;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PdfCanvasElement(
    String id,
    String type,
    String name,
    Float x,
    Float y,
    Float width,
    Float height,
    Float rotation,
    Integer zIndex,
    Float opacity,
    Boolean locked,
    Boolean visible,
    String groupId,
    // Text
    String content,
    String fontFamily,
    Float fontSize,
    Boolean bold,
    Boolean italic,
    Boolean underline,
    String textAlign,
    String verticalAlign,
    String textColor,
    Float lineHeight,
    Float letterSpacing,
    // Box / Shape / Shadow
    String backgroundColor,
    String borderColor,
    Float borderWidth,
    String borderStyle,
    Float borderRadius,
    Float paddingTop,
    Float paddingRight,
    Float paddingBottom,
    Float paddingLeft,
    Boolean shadowEnabled,
    String shadowColor,
    Float shadowOffsetX,
    Float shadowOffsetY,
    Float shadowBlur,
    Float shadowOpacity,
    // Line
    String lineDirection,
    String strokeColor,
    Float strokeWidth,
    String strokeStyle,
    // Image / Logo
    String assetId,
    Boolean preserveAspectRatio,
    String objectFit,
    Float cropX,
    Float cropY,
    Float cropWidth,
    Float cropHeight) {

  public static PdfCanvasElement text(
      String id,
      String name,
      float x,
      float y,
      float width,
      float height,
      int zIndex,
      String content,
      String fontFamily,
      float fontSize,
      boolean bold,
      boolean italic,
      String textAlign,
      String verticalAlign,
      String textColor) {
    return new PdfCanvasElement(
        id, "TEXT", name, x, y, width, height, 0f, zIndex, 1f, false, true, null,
        content, fontFamily, fontSize, bold, italic, false, textAlign, verticalAlign, textColor,
        1.25f, 0f,
        null, null, 0f, "SOLID", 0f, 0f, 0f, 0f, 0f,
        false, "#0F172A", 1f, 2f, 4f, 0.2f,
        null, null, null, null,
        null, null, null, null, null, null, null);
  }

  public static PdfCanvasElement logo(
      String id,
      String name,
      float x,
      float y,
      float width,
      float height,
      int zIndex) {
    return new PdfCanvasElement(
        id, "LOGO", name, x, y, width, height, 0f, zIndex, 1f, false, true, null,
        null, null, null, null, null, null, null, null, null, null, null,
        null, null, 0f, "SOLID", 0f, 0f, 0f, 0f, 0f,
        false, "#0F172A", 1f, 2f, 4f, 0.2f,
        null, null, null, null,
        null, true, "CONTAIN", 0f, 0f, 1f, 1f);
  }
}
