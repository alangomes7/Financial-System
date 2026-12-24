package br.com.financial.pdf;

import br.com.financial.company.entity.Company;
import br.com.financial.pdf.design.CompanyPdfSettingsResponse;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.pdf.BaseFont;
import java.awt.Color;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import org.springframework.util.StringUtils;

public final class PdfBrandingTheme {

  public static final String DEFAULT_PRIMARY_HEX = "#312E81";
  public static final String DEFAULT_SECONDARY_HEX = "#4338CA";
  public static final String DEFAULT_ACCENT_HEX = "#4F46E5";

  private static final Color DEFAULT_PRIMARY = new Color(49, 46, 129);
  private static final Color DEFAULT_SECONDARY = new Color(67, 56, 202);
  private static final Color DEFAULT_ACCENT = new Color(79, 70, 229);
  private static final Color SLATE_900 = new Color(15, 23, 42);

  private final Color primary;
  private final Color secondary;
  private final Color accent;
  private final Color onPrimary;
  private final Color onPrimaryMuted;
  private final Color sectionTitle;
  private final Color softTint;
  private final Color borderAccent;
  private final Color tableHeaderBg;
  private final Color tableHeaderText;
  private final Color accentHighlight;
  private final byte[] logoBytes;
  private final boolean customPalette;
  private CompanyPdfSettingsResponse pdfSettings;
  private Company company;
  private Map<String, byte[]> assetBytes = Collections.emptyMap();

  private PdfBrandingTheme(
      Color primary,
      Color secondary,
      Color accent,
      Color onPrimary,
      Color onPrimaryMuted,
      Color sectionTitle,
      Color softTint,
      Color borderAccent,
      Color tableHeaderBg,
      Color tableHeaderText,
      Color accentHighlight,
      byte[] logoBytes,
      boolean customPalette) {
    this.primary = primary;
    this.secondary = secondary;
    this.accent = accent;
    this.onPrimary = onPrimary;
    this.onPrimaryMuted = onPrimaryMuted;
    this.sectionTitle = sectionTitle;
    this.softTint = softTint;
    this.borderAccent = borderAccent;
    this.tableHeaderBg = tableHeaderBg;
    this.tableHeaderText = tableHeaderText;
    this.accentHighlight = accentHighlight;
    this.logoBytes = logoBytes != null ? Arrays.copyOf(logoBytes, logoBytes.length) : null;
    this.customPalette = customPalette;
  }

  public static PdfBrandingTheme resolve(
      String primaryHex, String secondaryHex, String accentHex, byte[] logoBytes) {
    Color parsedPrimary = parseHexOrNull(primaryHex);
    Color parsedSecondary = parseHexOrNull(secondaryHex);
    Color parsedAccent = parseHexOrNull(accentHex);

    boolean hasCustomPalette =
        parsedPrimary != null || parsedSecondary != null || parsedAccent != null;

    Color primary = parsedPrimary != null ? parsedPrimary : DEFAULT_PRIMARY;
    Color secondary =
        parsedSecondary != null
            ? parsedSecondary
            : (parsedPrimary != null ? darken(primary, 0.16) : DEFAULT_SECONDARY);
    Color accent =
        parsedAccent != null
            ? parsedAccent
            : (parsedPrimary != null
                ? (contrastRatio(primary, Color.WHITE) < 3.0
                    ? darken(primary, 0.30)
                    : blend(primary, Color.WHITE, 0.16))
                : DEFAULT_ACCENT);

    Color onPrimary =
        contrastRatio(primary, Color.WHITE) >= contrastRatio(primary, SLATE_900)
            ? Color.WHITE
            : SLATE_900;
    Color onPrimaryMuted = blend(onPrimary, primary, 0.22);
    Color sectionTitle = ensureMinContrastOnWhite(primary, 4.5);
    Color softTint = blend(Color.WHITE, primary, 0.08);
    Color borderAccent = blend(Color.WHITE, secondary, 0.28);
    Color tableHeaderBg = blend(Color.WHITE, primary, 0.10);
    Color accentHighlight = ensureMinContrastOnWhite(accent, 4.0);

    return new PdfBrandingTheme(
        primary,
        secondary,
        accent,
        onPrimary,
        onPrimaryMuted,
        sectionTitle,
        softTint,
        borderAccent,
        tableHeaderBg,
        sectionTitle,
        accentHighlight,
        logoBytes,
        hasCustomPalette);
  }

  public Color primary() {
    return primary;
  }

  public Color secondary() {
    return secondary;
  }

  public Color accent() {
    return accent;
  }

  public Color onPrimary() {
    return onPrimary;
  }

  public Color onPrimaryMuted() {
    return onPrimaryMuted;
  }

  public Color sectionTitle() {
    return sectionTitle;
  }

  public Color softTint() {
    return softTint;
  }

  public Color borderAccent() {
    return borderAccent;
  }

  public Color tableHeaderBg() {
    return tableHeaderBg;
  }

  public Color tableHeaderText() {
    return tableHeaderText;
  }

  public Color accentHighlight() {
    return accentHighlight;
  }

  public byte[] logoBytes() {
    return logoBytes != null ? Arrays.copyOf(logoBytes, logoBytes.length) : null;
  }

  public boolean hasLogo() {
    return logoBytes != null && logoBytes.length > 0;
  }

  public boolean isCustomPalette() {
    return customPalette;
  }

  public CompanyPdfSettingsResponse pdfSettings() {
    return pdfSettings;
  }

  public Company company() {
    return company;
  }

  public Map<String, byte[]> assetBytes() {
    return assetBytes != null ? assetBytes : Collections.emptyMap();
  }

  public PdfBrandingTheme withPdfDesign(CompanyPdfSettingsResponse pdfSettings, Company company) {
    return withPdfDesign(pdfSettings, company, Collections.emptyMap());
  }

  public PdfBrandingTheme withPdfDesign(
      CompanyPdfSettingsResponse pdfSettings, Company company, Map<String, byte[]> assetBytes) {
    this.pdfSettings = pdfSettings;
    this.company = company;
    this.assetBytes = assetBytes != null ? assetBytes : Collections.emptyMap();
    return this;
  }

  public Font titleFont() {
    return font(16f, Font.BOLD, onPrimary);
  }

  public Font companyNameFont() {
    return font(13f, Font.BOLD, onPrimary);
  }

  public Font headerSubFont() {
    return font(9f, Font.NORMAL, onPrimaryMuted);
  }

  public Font sectionFont() {
    return font(11f, Font.BOLD, sectionTitle);
  }

  public Font tableHeaderFont() {
    return font(8.5f, Font.BOLD, tableHeaderText);
  }

  public Font accentBoldFont(float size) {
    return font(size, Font.BOLD, accentHighlight);
  }

  public static Font font(float size, int style, Color color) {
    return FontFactory.getFont(
        FontFactory.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED, size, style, color);
  }

  static Color parseHexOrNull(String hex) {
    if (!StringUtils.hasText(hex)) {
      return null;
    }
    String trimmed = hex.trim();
    if (!trimmed.matches("^#[0-9A-Fa-f]{6}$")) {
      return null;
    }
    return new Color(
        Integer.parseInt(trimmed.substring(1, 3), 16),
        Integer.parseInt(trimmed.substring(3, 5), 16),
        Integer.parseInt(trimmed.substring(5, 7), 16));
  }

  public static double contrastRatio(Color a, Color b) {
    double l1 = relativeLuminance(a);
    double l2 = relativeLuminance(b);
    double lighter = Math.max(l1, l2);
    double darker = Math.min(l1, l2);
    return (lighter + 0.05) / (darker + 0.05);
  }

  private static double relativeLuminance(Color c) {
    double r = linearizeChannel(c.getRed() / 255.0);
    double g = linearizeChannel(c.getGreen() / 255.0);
    double b = linearizeChannel(c.getBlue() / 255.0);
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  }

  private static double linearizeChannel(double c) {
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  }

  private static Color ensureMinContrastOnWhite(Color color, double minRatio) {
    Color candidate = color;
    for (int i = 0; i < 20; i++) {
      if (contrastRatio(candidate, Color.WHITE) >= minRatio) {
        return candidate;
      }
      candidate = darken(candidate, 0.14);
    }
    return SLATE_900;
  }

  private static Color darken(Color color, double fraction) {
    double factor = Math.max(0.0, 1.0 - fraction);
    return new Color(
        clamp((int) Math.round(color.getRed() * factor)),
        clamp((int) Math.round(color.getGreen() * factor)),
        clamp((int) Math.round(color.getBlue() * factor)));
  }

  private static Color blend(Color from, Color to, double ratio) {
    double clamped = Math.max(0.0, Math.min(1.0, ratio));
    return new Color(
        clamp((int) Math.round(from.getRed() * (1.0 - clamped) + to.getRed() * clamped)),
        clamp((int) Math.round(from.getGreen() * (1.0 - clamped) + to.getGreen() * clamped)),
        clamp((int) Math.round(from.getBlue() * (1.0 - clamped) + to.getBlue() * clamped)));
  }

  private static int clamp(int value) {
    return Math.max(0, Math.min(255, value));
  }
}
