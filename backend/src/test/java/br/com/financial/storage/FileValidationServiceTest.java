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
    props.setMaxReminderAttachmentSizeBytes(10_485_760L);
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

    MockMultipartFile pdf =
        new MockMultipartFile(
            "files", "../../folder/boleto.pdf", "application/pdf", TestFileFixtures.pdfBytes(10_485_760));
    ValidatedUpload pdfRes = validationService.validateReminderAttachment(pdf);
    assertThat(pdfRes.detectedContentType()).isEqualTo("application/pdf");
    assertThat(pdfRes.sanitizedFileName()).isEqualTo("boleto.pdf");
    assertThat(pdfRes.size()).isEqualTo(10_485_760L);
  }

  @Test
  void shouldRejectOversizedEmptySpoofedAndDisallowedFiles() {
    MockMultipartFile oversizedPhoto =
        new MockMultipartFile(
            "file", "huge.png", "image/png", TestFileFixtures.pngBytes(512_001));
    assertThatThrownBy(() -> validationService.validateCustomerPhoto(oversizedPhoto))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("500 KB");

    MockMultipartFile oversizedPdf =
        new MockMultipartFile(
            "files", "huge.pdf", "application/pdf", TestFileFixtures.pdfBytes(10_485_761));
    assertThatThrownBy(() -> validationService.validateReminderAttachment(oversizedPdf))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("10 MB");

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

    // Spoofed executable/plain-text renamed to .pdf or .png must fail magic-byte inspection
    MockMultipartFile spoofedPdf =
        new MockMultipartFile(
            "files",
            "script.pdf",
            "application/pdf",
            "MZ-not-a-pdf".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> validationService.validateReminderAttachment(spoofedPdf))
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
