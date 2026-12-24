package br.com.financial.pdf.design;

import br.com.financial.common.exception.BadRequestException;
import com.lowagie.text.Rectangle;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/** Validates structured v2 WYSIWYG canvas PDF design JSON documents before saving or rendering. */
public final class PdfDesignValidator {

  public static final int SUPPORTED_VERSION = 2;
  private static final int MAX_ELEMENTS = 150;
  private static final int MAX_TEXT_LENGTH = 4000;
  private static final float DEFAULT_MARGIN_H = 36f;
  private static final float DEFAULT_MARGIN_V = 28f;
  private static final float BOUNDARY_TOLERANCE = 1.0f;

  private static final Pattern HEX_COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
  private static final Pattern DANGEROUS_CONTENT =
      Pattern.compile(
          "<\\s*/?\\s*(script|iframe|object|embed|style|link|foreignObject)\\b|javascript\\s*:|\\bon[a-z]+\\s*=",
          Pattern.CASE_INSENSITIVE);

  private static final Set<String> ALLOWED_TYPES =
      Set.of("TEXT", "LOGO", "IMAGE", "RECTANGLE", "CIRCLE", "LINE");
  private static final Set<String> ALLOWED_FONTS =
      Set.of("HELVETICA", "TIMES_ROMAN", "COURIER");
  private static final Set<String> ALLOWED_TEXT_ALIGNS =
      Set.of("LEFT", "CENTER", "RIGHT", "JUSTIFY");
  private static final Set<String> ALLOWED_VERTICAL_ALIGNS = Set.of("TOP", "MIDDLE", "BOTTOM");
  private static final Set<String> ALLOWED_BORDER_STYLES = Set.of("SOLID", "DASHED", "DOTTED");
  private static final Set<String> ALLOWED_LINE_DIRECTIONS =
      Set.of("HORIZONTAL", "VERTICAL", "DIAGONAL");
  private static final Set<String> ALLOWED_OBJECT_FITS = Set.of("CONTAIN", "COVER", "FILL");
  private static final Set<String> ALLOWED_PAGE_SIZES = Set.of("A4", "LETTER", "LEGAL");
  private static final Set<String> ALLOWED_ORIENTATIONS = Set.of("PORTRAIT", "LANDSCAPE");

  private PdfDesignValidator() {}

  public static void validateSettings(UpdateCompanyPdfSettingsRequest request) {
    if (request == null) {
      throw new BadRequestException("PDF settings payload is required");
    }
    String pageSize = request.pageSize() != null ? request.pageSize().trim().toUpperCase() : "A4";
    String orientation =
        request.pageOrientation() != null
            ? request.pageOrientation().trim().toUpperCase()
            : "PORTRAIT";

    if (!ALLOWED_PAGE_SIZES.contains(pageSize)) {
      throw new BadRequestException("Unsupported page size: " + request.pageSize());
    }
    if (!ALLOWED_ORIENTATIONS.contains(orientation)) {
      throw new BadRequestException("Unsupported page orientation: " + request.pageOrientation());
    }
    if (request.headerDesign() != null) {
      validateDocument(request.headerDesign(), "headerDesign", pageSize, orientation);
    }
    if (request.footerDesign() != null) {
      validateDocument(request.footerDesign(), "footerDesign", pageSize, orientation);
    }
  }

  public static void validateDocument(PdfDesignDocument doc, String label) {
    validateDocument(doc, label, "A4", "PORTRAIT");
  }

  public static void validateDocument(
      PdfDesignDocument doc, String label, String pageSize, String orientation) {
    if (doc.version() != null && doc.version() != SUPPORTED_VERSION) {
      throw new BadRequestException(
          "Unsupported " + label + " schema version: " + doc.version() + " (expected " + SUPPORTED_VERSION + ")");
    }

    validateColor(doc.backgroundColor(), label + ".backgroundColor");
    validateColor(doc.borderTopColor(), label + ".borderTopColor");
    validateColor(doc.borderBottomColor(), label + ".borderBottomColor");
    validateRange(doc.backgroundOpacity(), 0f, 1f, label + ".backgroundOpacity");
    validateRange(doc.marginTop(), 0f, 144f, label + ".marginTop");
    validateRange(doc.marginRight(), 0f, 144f, label + ".marginRight");
    validateRange(doc.marginBottom(), 0f, 144f, label + ".marginBottom");
    validateRange(doc.marginLeft(), 0f, 144f, label + ".marginLeft");
    validateRange(doc.borderTopWidth(), 0f, 16f, label + ".borderTopWidth");
    validateRange(doc.borderBottomWidth(), 0f, 16f, label + ".borderBottomWidth");
    validateRange(doc.gridSize(), 1f, 64f, label + ".gridSize");
    validateRange(doc.width(), 200f, 1100f, label + ".width");
    validateRange(doc.height(), 20f, 360f, label + ".height");

    float marginLeft = doc.marginLeft() != null ? doc.marginLeft() : DEFAULT_MARGIN_H;
    float marginRight = doc.marginRight() != null ? doc.marginRight() : DEFAULT_MARGIN_H;
    Rectangle pageRect = PdfDesignRenderer.resolvePageSize(pageSize, orientation);
    float maxPrintableWidth = pageRect.getWidth() - marginLeft - marginRight;
    float canvasWidth = doc.width() != null ? doc.width() : maxPrintableWidth;
    float canvasHeight = doc.height() != null ? doc.height() : 92f;

    if (doc.width() != null && doc.width() > maxPrintableWidth + BOUNDARY_TOLERANCE) {
      throw new BadRequestException(
          label + ".width (" + doc.width() + ") exceeds printable page width (" + maxPrintableWidth + ")");
    }

    List<PdfCanvasElement> elements = doc.elements();
    if (elements == null) {
      return;
    }
    if (elements.size() > MAX_ELEMENTS) {
      throw new BadRequestException(
          label + " exceeds maximum allowed element count (" + MAX_ELEMENTS + ")");
    }

    Set<String> seenIds = new HashSet<>();
    for (int i = 0; i < elements.size(); i++) {
      PdfCanvasElement el = elements.get(i);
      if (el == null) {
        continue;
      }
      String ep = label + ".elements[" + i + "]";
      if (!StringUtils.hasText(el.id())) {
        throw new BadRequestException("Element id is required at " + ep);
      }
      if (!seenIds.add(el.id())) {
        throw new BadRequestException("Duplicate element id at " + ep + ": " + el.id());
      }
      if (el.type() == null || !ALLOWED_TYPES.contains(el.type().trim().toUpperCase())) {
        throw new BadRequestException("Unsupported element type at " + ep + ": " + el.type());
      }

      validateTextSecurity(el.name(), 200, ep + ".name");
      validateTextSecurity(el.content(), MAX_TEXT_LENGTH, ep + ".content");

      float x = el.x() != null ? el.x() : 0f;
      float y = el.y() != null ? el.y() : 0f;
      float w = el.width() != null ? el.width() : 10f;
      float h = el.height() != null ? el.height() : 10f;

      if (Float.isNaN(x) || Float.isInfinite(x) || x < 0f) {
        throw new BadRequestException(ep + ".x must be >= 0");
      }
      if (Float.isNaN(y) || Float.isInfinite(y) || y < 0f) {
        throw new BadRequestException(ep + ".y must be >= 0");
      }
      if (Float.isNaN(w) || Float.isInfinite(w) || w < 1f) {
        throw new BadRequestException(ep + ".width must be >= 1");
      }
      if (Float.isNaN(h) || Float.isInfinite(h) || h < 1f) {
        throw new BadRequestException(ep + ".height must be >= 1");
      }
      if (x + w > canvasWidth + BOUNDARY_TOLERANCE) {
        throw new BadRequestException(
            ep + " exceeds right canvas boundary (" + (x + w) + " > " + canvasWidth + ")");
      }
      if (y + h > canvasHeight + BOUNDARY_TOLERANCE) {
        throw new BadRequestException(
            ep + " exceeds bottom canvas boundary (" + (y + h) + " > " + canvasHeight + ")");
      }

      validateRange(el.rotation(), -360f, 360f, ep + ".rotation");
      validateRange(el.opacity(), 0f, 1f, ep + ".opacity");
      validateRange(el.fontSize(), 6f, 72f, ep + ".fontSize");
      validateRange(el.lineHeight(), 0.8f, 3.0f, ep + ".lineHeight");
      validateRange(el.letterSpacing(), -2f, 15f, ep + ".letterSpacing");
      validateRange(el.borderWidth(), 0f, 16f, ep + ".borderWidth");
      validateRange(el.strokeWidth(), 0f, 16f, ep + ".strokeWidth");
      validateRange(el.borderRadius(), 0f, 200f, ep + ".borderRadius");
      validateRange(el.paddingTop(), 0f, 60f, ep + ".paddingTop");
      validateRange(el.paddingRight(), 0f, 60f, ep + ".paddingRight");
      validateRange(el.paddingBottom(), 0f, 60f, ep + ".paddingBottom");
      validateRange(el.paddingLeft(), 0f, 60f, ep + ".paddingLeft");
      validateRange(el.shadowOffsetX(), -24f, 24f, ep + ".shadowOffsetX");
      validateRange(el.shadowOffsetY(), -24f, 24f, ep + ".shadowOffsetY");
      validateRange(el.shadowBlur(), 0f, 32f, ep + ".shadowBlur");
      validateRange(el.shadowOpacity(), 0f, 1f, ep + ".shadowOpacity");

      validateColor(el.textColor(), ep + ".textColor");
      validateColor(el.backgroundColor(), ep + ".backgroundColor");
      validateColor(el.borderColor(), ep + ".borderColor");
      validateColor(el.strokeColor(), ep + ".strokeColor");
      validateColor(el.shadowColor(), ep + ".shadowColor");

      validateEnum(el.fontFamily(), ALLOWED_FONTS, ep + ".fontFamily");
      validateEnum(el.textAlign(), ALLOWED_TEXT_ALIGNS, ep + ".textAlign");
      validateEnum(el.verticalAlign(), ALLOWED_VERTICAL_ALIGNS, ep + ".verticalAlign");
      validateEnum(el.borderStyle(), ALLOWED_BORDER_STYLES, ep + ".borderStyle");
      validateEnum(el.strokeStyle(), ALLOWED_BORDER_STYLES, ep + ".strokeStyle");
      validateEnum(el.lineDirection(), ALLOWED_LINE_DIRECTIONS, ep + ".lineDirection");
      validateEnum(el.objectFit(), ALLOWED_OBJECT_FITS, ep + ".objectFit");

      if (el.cropX() != null || el.cropY() != null || el.cropWidth() != null || el.cropHeight() != null) {
        float cx = el.cropX() != null ? el.cropX() : 0f;
        float cy = el.cropY() != null ? el.cropY() : 0f;
        float cw = el.cropWidth() != null ? el.cropWidth() : 1f;
        float ch = el.cropHeight() != null ? el.cropHeight() : 1f;
        validateRange(cx, 0f, 0.95f, ep + ".cropX");
        validateRange(cy, 0f, 0.95f, ep + ".cropY");
        validateRange(cw, 0.05f, 1f, ep + ".cropWidth");
        validateRange(ch, 0.05f, 1f, ep + ".cropHeight");
        if (cx + cw > 1.001f || cy + ch > 1.001f) {
          throw new BadRequestException("Invalid crop bounds at " + ep);
        }
      }

      if (StringUtils.hasText(el.assetId())) {
        try {
          UUID.fromString(el.assetId().trim());
        } catch (IllegalArgumentException ex) {
          throw new BadRequestException("Invalid assetId UUID at " + ep + ": " + el.assetId());
        }
      }
    }
  }

  public static Set<UUID> extractAssetIds(PdfDesignDocument... docs) {
    Set<UUID> ids = new LinkedHashSet<>();
    if (docs == null) {
      return ids;
    }
    for (PdfDesignDocument doc : docs) {
      if (doc == null || doc.elements() == null) {
        continue;
      }
      for (PdfCanvasElement el : doc.elements()) {
        if (el != null && StringUtils.hasText(el.assetId())) {
          try {
            ids.add(UUID.fromString(el.assetId().trim()));
          } catch (IllegalArgumentException ignored) {
            // Invalid UUIDs are rejected by validateDocument
          }
        }
      }
    }
    return ids;
  }

  private static void validateTextSecurity(String text, int maxLen, String field) {
    if (text == null) {
      return;
    }
    if (text.length() > maxLen) {
      throw new BadRequestException(field + " exceeds maximum length of " + maxLen);
    }
    if (DANGEROUS_CONTENT.matcher(text).find()) {
      throw new BadRequestException("Disallowed HTML/script content in " + field);
    }
  }

  private static void validateEnum(String value, Set<String> allowed, String field) {
    if (StringUtils.hasText(value) && !allowed.contains(value.trim().toUpperCase())) {
      throw new BadRequestException("Unsupported value for " + field + ": " + value);
    }
  }

  private static void validateColor(String color, String field) {
    if (color != null && !color.isBlank() && !HEX_COLOR.matcher(color.trim()).matches()) {
      throw new BadRequestException("Invalid hex color for " + field + ": " + color);
    }
  }

  private static void validateRange(Float value, float min, float max, String field) {
    if (value != null
        && (Float.isNaN(value) || Float.isInfinite(value) || value < min || value > max)) {
      throw new BadRequestException(field + " must be between " + min + " and " + max);
    }
  }

  public static float defaultMarginV() {
    return DEFAULT_MARGIN_V;
  }

  public static float defaultMarginH() {
    return DEFAULT_MARGIN_H;
  }
}
