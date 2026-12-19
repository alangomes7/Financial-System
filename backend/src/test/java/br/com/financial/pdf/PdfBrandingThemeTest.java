package br.com.financial.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.StorageProperties;
import br.com.financial.support.TestFileFixtures;
import java.awt.Color;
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

    // Light yellow brand primary must automatically choose dark text on primary & darkened section titles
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
    // 4:1 aspect ratio -> 80w x 20h
    assertThat(img.getScaledWidth() / img.getScaledHeight()).isCloseTo(4.0f, org.assertj.core.data.Offset.offset(0.05f));
  }

  @Test
  void shouldAcceptTransparentPngAndRejectOpaquePngOrJpegLogos() {
    FileValidationService validator = new FileValidationService(new StorageProperties());

    byte[] transparent = TestFileFixtures.transparentPngBytes(120, 60);
    MockMultipartFile validLogo =
        new MockMultipartFile("file", "brand.png", "image/png", transparent);
    assertThat(validator.validateCompanyLogo(validLogo).detectedContentType()).isEqualTo("image/png");

    byte[] opaque = TestFileFixtures.opaquePngBytes(120, 60);
    MockMultipartFile opaqueLogo =
        new MockMultipartFile("file", "opaque.png", "image/png", opaque);
    assertThatThrownBy(() -> validator.validateCompanyLogo(opaqueLogo))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("transparent");

    byte[] jpeg = TestFileFixtures.jpegBytes(500);
    MockMultipartFile jpegLogo =
        new MockMultipartFile("file", "photo.jpg", "image/jpeg", jpeg);
    assertThatThrownBy(() -> validator.validateCompanyLogo(jpegLogo))
        .isInstanceOf(BadRequestException.class);
  }
}
