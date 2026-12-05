package br.com.financial.whatsapp.service;

import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class WhatsAppMediaValidator {

  public static final String CONTENT_TYPE_PDF = "application/pdf";
  public static final String CONTENT_TYPE_JPEG = "image/jpeg";
  public static final String CONTENT_TYPE_PNG = "image/png";

  private static final Map<String, Set<String>> ALLOWED_EXTENSIONS =
      Map.of(
          CONTENT_TYPE_PDF, Set.of(".pdf"),
          CONTENT_TYPE_JPEG, Set.of(".jpg", ".jpeg"),
          CONTENT_TYPE_PNG, Set.of(".png"));

  private final WhatsAppProperties properties;

  public WhatsAppMediaValidator(WhatsAppProperties properties) {
    this.properties = properties;
  }

  public ValidatedMedia validateDocument(MultipartFile file) {
    return validate(file, Set.of(CONTENT_TYPE_PDF), properties.getMaxDocumentSizeBytes());
  }

  public ValidatedMedia validateImage(MultipartFile file) {
    return validate(
        file, Set.of(CONTENT_TYPE_JPEG, CONTENT_TYPE_PNG), properties.getMaxImageSizeBytes());
  }

  public ValidatedMedia validateGeneratedPdf(String filename, byte[] content) {
    if (content == null || content.length == 0) {
      throw new InvalidRequestException("Generated PDF document is empty.");
    }
    if (content.length > properties.getMaxDocumentSizeBytes()) {
      throw new InvalidRequestException(
          "Generated PDF exceeds maximum allowed size of "
              + properties.getMaxDocumentSizeBytes()
              + " bytes.");
    }
    String cleanName = sanitizeFilename(filename);
    if (!cleanName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
      cleanName = cleanName + ".pdf";
    }
    validateSignature(CONTENT_TYPE_PDF, content);
    return new ValidatedMedia(cleanName, CONTENT_TYPE_PDF, ".pdf", content, sha256Hex(content));
  }

  private ValidatedMedia validate(MultipartFile file, Set<String> allowedTypes, long maxSizeBytes) {
    if (file == null || file.isEmpty()) {
      throw new InvalidRequestException("An attachment file is required and must not be empty.");
    }
    if (file.getSize() > maxSizeBytes) {
      throw new InvalidRequestException(
          "File exceeds the maximum allowed size of " + maxSizeBytes + " bytes.");
    }
    String contentType = normalizeContentType(file.getContentType());
    if (!allowedTypes.contains(contentType)) {
      throw new InvalidRequestException(
          "Unsupported media type '"
              + contentType
              + "'. Allowed types: "
              + String.join(", ", allowedTypes));
    }
    String cleanName = sanitizeFilename(file.getOriginalFilename());
    String extension = extractExtension(cleanName);
    Set<String> validExts = ALLOWED_EXTENSIONS.get(contentType);
    if (extension == null || validExts == null || !validExts.contains(extension)) {
      throw new InvalidRequestException(
          "File extension does not match declared MIME type " + contentType + ".");
    }
    byte[] content;
    try {
      content = file.getBytes();
    } catch (IOException ex) {
      throw new InvalidRequestException("Failed to read uploaded attachment.");
    }
    if (content.length == 0 || content.length > maxSizeBytes) {
      throw new InvalidRequestException("Invalid attachment byte size.");
    }
    validateSignature(contentType, content);
    return new ValidatedMedia(cleanName, contentType, extension, content, sha256Hex(content));
  }

  public static String normalizeContentType(String rawContentType) {
    if (rawContentType == null) {
      return "";
    }
    int semicolon = rawContentType.indexOf(';');
    String base = semicolon >= 0 ? rawContentType.substring(0, semicolon) : rawContentType;
    String normalized = base.trim().toLowerCase(Locale.ROOT);
    if ("image/jpg".equals(normalized)) {
      return CONTENT_TYPE_JPEG;
    }
    return normalized;
  }

  public static String sanitizeFilename(String rawFilename) {
    if (rawFilename == null || rawFilename.isBlank()) {
      throw new InvalidRequestException("Attachment filename is required.");
    }
    String basename = rawFilename.replace('\\', '/');
    int lastSlash = basename.lastIndexOf('/');
    if (lastSlash >= 0) {
      basename = basename.substring(lastSlash + 1);
    }
    String cleaned = basename.replaceAll("[\\p{Cntrl}\"<>|?*:]", "").trim();
    if (cleaned.isEmpty() || ".".equals(cleaned) || "..".equals(cleaned)) {
      throw new InvalidRequestException("Invalid attachment filename.");
    }
    return cleaned.length() > 255 ? cleaned.substring(cleaned.length() - 255) : cleaned;
  }

  private static String extractExtension(String filename) {
    int dot = filename.lastIndexOf('.');
    if (dot <= 0 || dot == filename.length() - 1) {
      return null;
    }
    return filename.substring(dot).toLowerCase(Locale.ROOT);
  }

  private static void validateSignature(String contentType, byte[] content) {
    boolean valid =
        switch (contentType) {
          case CONTENT_TYPE_PDF ->
              content.length >= 5
                  && new String(content, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-");
          case CONTENT_TYPE_PNG ->
              content.length >= 8
                  && (content[0] & 0xFF) == 0x89
                  && content[1] == 0x50
                  && content[2] == 0x4E
                  && content[3] == 0x47
                  && content[4] == 0x0D
                  && content[5] == 0x0A
                  && content[6] == 0x1A
                  && content[7] == 0x0A;
          case CONTENT_TYPE_JPEG ->
              content.length >= 3
                  && (content[0] & 0xFF) == 0xFF
                  && (content[1] & 0xFF) == 0xD8
                  && (content[2] & 0xFF) == 0xFF;
          default -> false;
        };
    if (!valid) {
      throw new InvalidRequestException(
          "File signature does not match declared MIME type " + contentType + ".");
    }
  }

  private static String sha256Hex(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }

  public record ValidatedMedia(
      String originalFilename,
      String contentType,
      String extension,
      byte[] content,
      String sha256Checksum) {}
}
