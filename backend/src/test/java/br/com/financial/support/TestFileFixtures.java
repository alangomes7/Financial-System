package br.com.financial.support;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class TestFileFixtures {

  private static final byte[] PNG_HEADER =
      new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
  private static final byte[] JPEG_HEADER = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
  private static final byte[] WEBP_HEADER =
      new byte[] {'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};
  private static final byte[] PDF_HEADER = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

  private TestFileFixtures() {}

  public static byte[] pngBytes(int totalSize) {
    return padded(PNG_HEADER, totalSize, (byte) 0x01);
  }

  public static byte[] jpegBytes(int totalSize) {
    return padded(JPEG_HEADER, totalSize, (byte) 0x02);
  }

  public static byte[] webpBytes(int totalSize) {
    return padded(WEBP_HEADER, totalSize, (byte) 0x03);
  }

  public static byte[] pdfBytes(int totalSize) {
    return padded(PDF_HEADER, totalSize, (byte) ' ');
  }

  private static byte[] padded(byte[] header, int totalSize, byte fill) {
    int size = Math.max(header.length, totalSize);
    byte[] result = new byte[size];
    Arrays.fill(result, fill);
    System.arraycopy(header, 0, result, 0, header.length);
    return result;
  }
}
