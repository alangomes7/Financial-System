package br.com.financial.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;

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

  public static byte[] transparentPngBytes(int width, int height) {
    BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics();
    g.setColor(new Color(16, 185, 129, 255));
    g.fillRect(Math.max(1, width / 4), Math.max(1, height / 4), Math.max(1, width / 2), Math.max(1, height / 2));
    g.dispose();
    return encodePng(img);
  }

  public static byte[] opaquePngBytes(int width, int height) {
    BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = img.createGraphics();
    g.setColor(new Color(30, 64, 175));
    g.fillRect(0, 0, width, height);
    g.dispose();
    return encodePng(img);
  }

  private static byte[] encodePng(BufferedImage img) {
    try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
      ImageIO.write(img, "png", baos);
      return baos.toByteArray();
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to encode test PNG", ex);
    }
  }

  private static byte[] padded(byte[] header, int totalSize, byte fill) {
    int size = Math.max(header.length, totalSize);
    byte[] result = new byte[size];
    Arrays.fill(result, fill);
    System.arraycopy(header, 0, result, 0, header.length);
    return result;
  }
}
