package br.com.financial.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.StorageProperties;
import br.com.financial.support.TestFileFixtures;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class PdfBrandingThemeTest {

  @Test
  void shouldResolveDefaultFallbackPaletteAndCustomPalettesWithHighWcagContrast() {
    PdfBrandingTheme fallback = PdfBrandingTheme.resolve(null, null, null, null);
    assertThat(fallback.isCustomPalette()).isFalse();
    assertThat(fallback.hasLogo()).isFalse();
    assertThat(fallback.primary()).isEqualTo(new Color(49, 46, 129));
    assertThat(fallback.onPrimary()).isEqualTo(Color.WHITE);
    assertThat(PdfBrandingTheme.contrastRatio(fallback.sectionTitle(), Color.WHITE))
        .isGreaterThanOrEqualTo(4.5);

    PdfBrandingTheme lightBrand = PdfBrandingTheme.resolve("#FACC15", null, null, null);
    assertThat(lightBrand.isCustomPalette()).isTrue();
    assertThat(lightBrand.onPrimary()).isEqualTo(new Color(15, 23, 42));
    assertThat(PdfBrandingTheme.contrastRatio(lightBrand.sectionTitle(), Color.WHITE))
        .isGreaterThanOrEqualTo(4.5);
    assertThat(PdfBrandingTheme.contrastRatio(lightBrand.accentHighlight(), Color.WHITE))
        .isGreaterThanOrEqualTo(4.0);
  }

  @Test
  void shouldPreserveLogoAspectRatioWithoutDistortion() {
    byte[] wideLogo = TestFileFixtures.transparentPngBytes(200, 50);
    com.lowagie.text.Image img = PdfBrandingRenderer.loadLogoImage(wideLogo, 80f, 40f);
    assertThat(img).isNotNull();
    assertThat(img.getScaledWidth()).isLessThanOrEqualTo(80.1f);
    assertThat(img.getScaledHeight()).isLessThanOrEqualTo(40.1f);
    assertThat(img.getScaledWidth() / img.getScaledHeight())
        .isCloseTo(4.0f, org.assertj.core.data.Offset.offset(0.05f));
  }

  @Test
  void shouldAcceptPngAndJpegLogosAndRejectInvalidOrOversizedLogos() {
    FileValidationService validator = new FileValidationService(new StorageProperties());

    byte[] transparent = TestFileFixtures.transparentPngBytes(120, 60);
    MockMultipartFile validPngLogo =
        new MockMultipartFile("file", "brand.png", "image/png", transparent);
    assertThat(validator.validateCompanyLogo(validPngLogo).detectedContentType())
        .isEqualTo("image/png");

    byte[] opaque = TestFileFixtures.opaquePngBytes(120, 60);
    MockMultipartFile opaquePngLogo =
        new MockMultipartFile("file", "opaque.png", "image/png", opaque);
    assertThat(validator.validateCompanyLogo(opaquePngLogo).detectedContentType())
        .isEqualTo("image/png");

    byte[] validJpeg = validJpegBytes(100, 60);
    MockMultipartFile jpegLogo =
        new MockMultipartFile("file", "photo.jpg", "image/jpeg", validJpeg);
    assertThat(validator.validateCompanyLogo(jpegLogo).detectedContentType())
        .isEqualTo("image/jpeg");

    MockMultipartFile pdfAsLogo =
        new MockMultipartFile(
            "file", "doc.pdf", "application/pdf", TestFileFixtures.pdfBytes(100));
    assertThatThrownBy(() -> validator.validateCompanyLogo(pdfAsLogo))
        .isInstanceOf(BadRequestException.class);

    MockMultipartFile svgScript =
        new MockMultipartFile(
            "file",
            "xss.svg",
            "image/svg+xml",
            "<svg><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> validator.validateCompanyLogo(svgScript))
        .isInstanceOf(BadRequestException.class);

    MockMultipartFile oversized =
        new MockMultipartFile(
            "file", "big.png", "image/png", TestFileFixtures.pngBytes(2_097_153));
    assertThatThrownBy(() -> validator.validateCompanyLogo(oversized))
        .isInstanceOf(BadRequestException.class);
  }

  private static byte[] validJpegBytes(int w, int h) {
    try {
      java.awt.image.BufferedImage img =
          new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      javax.imageio.ImageIO.write(img, "jpg", out);
      return out.toByteArray();
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
  }
}
