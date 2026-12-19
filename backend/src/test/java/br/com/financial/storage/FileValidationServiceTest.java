package br.com.financial.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.storage.FileValidationService.ValidatedUpload;
import br.com.financial.support.TestFileFixtures;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class FileValidationServiceTest {

  private FileValidationService validationService;

  @BeforeEach
  void setUp() {
    StorageProperties props = new StorageProperties();
    props.setMaxFileSizeBytes(512_000L);
    validationService = new FileValidationService(props);
  }

  @Test
  void shouldAcceptValidImagesAndPdfsWithinConfiguredLimits() {
    MockMultipartFile jpeg =
        new MockMultipartFile(
            "file", "avatar.jpg", "image/jpeg", TestFileFixtures.jpegBytes(512_000));
    ValidatedUpload jpegRes = validationService.validateCustomerPhoto(jpeg);
    assertThat(jpegRes.detectedContentType()).isEqualTo("image/jpeg");
    assertThat(jpegRes.size()).isEqualTo(512_000L);

    MockMultipartFile png =
        new MockMultipartFile("file", "photo.png", "image/png", TestFileFixtures.pngBytes(256));
    assertThat(validationService.validateCustomerPhoto(png).detectedContentType())
        .isEqualTo("image/png");

    MockMultipartFile webp =
        new MockMultipartFile("file", "photo.webp", "image/webp", TestFileFixtures.webpBytes(256));
    assertThat(validationService.validateCustomerPhoto(webp).detectedContentType())
        .isEqualTo("image/webp");
  }

  @Test
  void shouldRejectOversizedEmptySpoofedAndDisallowedFiles() {
    MockMultipartFile oversizedPhoto =
        new MockMultipartFile(
            "file", "huge.png", "image/png", TestFileFixtures.pngBytes(512_001));
    assertThatThrownBy(() -> validationService.validateCustomerPhoto(oversizedPhoto))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("500 KB");

    MockMultipartFile empty =
        new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);
    assertThatThrownBy(() -> validationService.validateCustomerPhoto(empty))
        .isInstanceOf(BadRequestException.class);

    // PDF submitted as customer profile photo must be rejected
    MockMultipartFile pdfAsPhoto =
        new MockMultipartFile(
            "file", "doc.pdf", "application/pdf", TestFileFixtures.pdfBytes(100));
    assertThatThrownBy(() -> validationService.validateCustomerPhoto(pdfAsPhoto))
        .isInstanceOf(BadRequestException.class);

    MockMultipartFile svg =
        new MockMultipartFile(
            "file",
            "xss.svg",
            "image/svg+xml",
            "<svg onload=alert(1)></svg>".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> validationService.validateCustomerPhoto(svg))
        .isInstanceOf(BadRequestException.class);
  }
}
