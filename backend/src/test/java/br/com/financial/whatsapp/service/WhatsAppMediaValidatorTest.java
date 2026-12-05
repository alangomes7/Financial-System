package br.com.financial.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class WhatsAppMediaValidatorTest {

  private final WhatsAppProperties props = new WhatsAppProperties();
  private final WhatsAppMediaValidator validator = new WhatsAppMediaValidator(props);

  @Test
  void acceptsValidPdfJpegAndPngWithMatchingMagicBytes() {
    byte[] pdfBytes = "%PDF-1.4\nhello".getBytes(StandardCharsets.US_ASCII);
    MockMultipartFile pdf =
        new MockMultipartFile("file", "../receipt.pdf", "application/pdf", pdfBytes);
    var validatedPdf = validator.validateDocument(pdf);
    assertThat(validatedPdf.originalFilename()).isEqualTo("receipt.pdf");
    assertThat(validatedPdf.contentType()).isEqualTo("application/pdf");
    assertThat(validatedPdf.sha256Checksum()).hasSize(64);

    byte[] jpegBytes = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    MockMultipartFile jpeg = new MockMultipartFile("file", "photo.jpg", "image/jpg", jpegBytes);
    var validatedJpeg = validator.validateImage(jpeg);
    assertThat(validatedJpeg.contentType()).isEqualTo("image/jpeg");

    byte[] pngBytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    MockMultipartFile png = new MockMultipartFile("file", "banner.png", "image/png", pngBytes);
    var validatedPng = validator.validateImage(png);
    assertThat(validatedPng.contentType()).isEqualTo("image/png");
  }

  @Test
  void rejectsSpoofedSignatureAndOversizedFiles() {
    MockMultipartFile fakePdf =
        new MockMultipartFile(
            "file",
            "script.pdf",
            "application/pdf",
            "#!/bin/sh\nrm -rf /".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> validator.validateDocument(fakePdf))
        .isInstanceOf(InvalidRequestException.class);

    props.setMaxImageSizeBytes(4);
    MockMultipartFile tooBig =
        new MockMultipartFile(
            "file",
            "big.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01});
    assertThatThrownBy(() -> validator.validateImage(tooBig))
        .isInstanceOf(InvalidRequestException.class);
  }
}
