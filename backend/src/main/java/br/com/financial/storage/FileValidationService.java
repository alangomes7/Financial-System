package br.com.financial.storage;

import br.com.financial.common.exception.BadRequestException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class FileValidationService {

  private static final Set<String> PHOTO_MIME_TYPES =
      Set.of("image/jpeg", "image/png", "image/webp");
  private static final Set<String> PHOTO_EXTENSIONS =
      Set.of("jpg", "jpeg", "png", "webp");

  private static final Set<String> LOGO_MIME_TYPES = Set.of("image/png");
  private static final Set<String> LOGO_EXTENSIONS = Set.of("png");

  private final StorageProperties storageProperties;

  public record ValidatedUpload(
      String sanitizedFileName, String detectedContentType, byte[] bytes, long size) {}

  public ValidatedUpload validateCustomerPhoto(MultipartFile file) {
    return validate(
        file,
        PHOTO_MIME_TYPES,
        PHOTO_EXTENSIONS,
        "JPG, JPEG, PNG, or WEBP",
        storageProperties.getMaxFileSizeBytes());
  }

  public ValidatedUpload validateCompanyLogo(MultipartFile file) {
    ValidatedUpload upload =
        validate(
            file,
            LOGO_MIME_TYPES,
            LOGO_EXTENSIONS,
            "PNG with transparent background",
            storageProperties.getMaxCompanyLogoSizeBytes());

    BufferedImage image;
    try {
      image = ImageIO.read(new ByteArrayInputStream(upload.bytes()));
    } catch (IOException | RuntimeException ex) {
      throw new BadRequestException("Invalid PNG logo file");
    }

    if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
      throw new BadRequestException("Invalid PNG logo file");
    }
    if (image.getColorModel() == null || !image.getColorModel().hasAlpha()) {
      throw new BadRequestException(
          "Company logo must be a PNG image with a transparent background (alpha channel)");
    }

    boolean hasTransparentPixel = false;
    int width = image.getWidth();
    int height = image.getHeight();
    outer:
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int alpha = (image.getRGB(x, y) >>> 24) & 0xFF;
        if (alpha < 255) {
          hasTransparentPixel = true;
          break outer;
        }
      }
    }
    if (!hasTransparentPixel) {
      throw new BadRequestException(
          "Company logo must be a PNG image with a transparent background (no opaque background)");
    }

    return upload;
  }

  private ValidatedUpload validate(
      MultipartFile file,
      Set<String> allowedMimeTypes,
      Set<String> allowedExtensions,
      String allowedTypesLabel,
      long maxBytes) {
    if (file == null || file.isEmpty()) {
      throw new BadRequestException("File is required and cannot be empty");
    }

    if (file.getSize() > maxBytes) {
      throw new BadRequestException(
          "File size exceeds the maximum allowed limit of " + formatLimit(maxBytes));
    }

    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException ex) {
      throw new BadRequestException("Unable to read uploaded file content");
    }

    if (bytes.length == 0) {
      throw new BadRequestException("File is required and cannot be empty");
    }
    if (bytes.length > maxBytes) {
      throw new BadRequestException(
          "File size exceeds the maximum allowed limit of " + formatLimit(maxBytes));
    }

    String sanitizedName = sanitizeFileName(file.getOriginalFilename());
    String extension = extractExtension(sanitizedName);
    if (StringUtils.hasText(extension) && !allowedExtensions.contains(extension)) {
      throw new BadRequestException(
          "Unsupported file extension. Allowed formats: " + allowedTypesLabel);
    }

    String detectedType = detectMagicMimeType(bytes);
    if (detectedType == null || !allowedMimeTypes.contains(detectedType)) {
      throw new BadRequestException(
          "Unsupported or invalid file content. Allowed formats: " + allowedTypesLabel);
    }

    String declaredType = normalizeMimeType(file.getContentType());
    if (StringUtils.hasText(declaredType)
        && !"application/octet-stream".equals(declaredType)
        && !declaredType.equals(detectedType)) {
      throw new BadRequestException(
          "Declared file content type ("
              + declaredType
              + ") does not match actual file format ("
              + detectedType
              + ")");
    }

    if (StringUtils.hasText(extension) && !extensionMatchesMime(extension, detectedType)) {
      throw new BadRequestException(
          "File extension does not match actual file content (" + detectedType + ")");
    }

    if (!StringUtils.hasText(extension)) {
      sanitizedName = sanitizedName + defaultExtensionForMime(detectedType);
    }

    return new ValidatedUpload(sanitizedName, detectedType, bytes, bytes.length);
  }

  static String sanitizeFileName(String rawName) {
    if (!StringUtils.hasText(rawName)) {
      return "file";
    }
    String base = rawName.replace('\\', '/');
    int lastSlash = base.lastIndexOf('/');
    if (lastSlash >= 0) {
      base = base.substring(lastSlash + 1);
    }
    base = base.replaceAll("[\\p{Cntrl}]", "").trim();
    if (base.isEmpty() || ".".equals(base) || "..".equals(base)) {
      return "file";
    }
    if (base.length() > 200) {
      String ext = extractExtension(base);
      if (StringUtils.hasText(ext) && ext.length() < 10) {
        int stemLimit = 200 - ext.length() - 1;
        base = base.substring(0, stemLimit) + "." + ext;
      } else {
        base = base.substring(0, 200);
      }
    }
    return base;
  }

  static String detectMagicMimeType(byte[] bytes) {
    if (bytes.length >= 5
        && bytes[0] == '%'
        && bytes[1] == 'P'
        && bytes[2] == 'D'
        && bytes[3] == 'F'
        && bytes[4] == '-') {
      return "application/pdf";
    }
    if (bytes.length >= 3
        && (bytes[0] & 0xFF) == 0xFF
        && (bytes[1] & 0xFF) == 0xD8
        && (bytes[2] & 0xFF) == 0xFF) {
      return "image/jpeg";
    }
    if (bytes.length >= 8
        && (bytes[0] & 0xFF) == 0x89
        && bytes[1] == 0x50
        && bytes[2] == 0x4E
        && bytes[3] == 0x47
        && bytes[4] == 0x0D
        && bytes[5] == 0x0A
        && bytes[6] == 0x1A
        && bytes[7] == 0x0A) {
      return "image/png";
    }
    if (bytes.length >= 12) {
      String riff = new String(bytes, 0, 4, StandardCharsets.US_ASCII);
      String webp = new String(bytes, 8, 4, StandardCharsets.US_ASCII);
      if ("RIFF".equals(riff) && "WEBP".equals(webp)) {
        return "image/webp";
      }
    }
    return null;
  }

  private static String normalizeMimeType(String raw) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    String lower = raw.trim().toLowerCase(Locale.ROOT);
    int semi = lower.indexOf(';');
    if (semi >= 0) {
      lower = lower.substring(0, semi).trim();
    }
    if ("image/jpg".equals(lower)) {
      return "image/jpeg";
    }
    return lower;
  }

  private static String extractExtension(String filename) {
    int dot = filename.lastIndexOf('.');
    if (dot < 0 || dot == filename.length() - 1) {
      return "";
    }
    return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
  }

  private static boolean extensionMatchesMime(String ext, String mime) {
    return switch (mime) {
      case "application/pdf" -> "pdf".equals(ext);
      case "image/jpeg" -> "jpg".equals(ext) || "jpeg".equals(ext);
      case "image/png" -> "png".equals(ext);
      case "image/webp" -> "webp".equals(ext);
      default -> false;
    };
  }

  private static String defaultExtensionForMime(String mime) {
    return switch (mime) {
      case "application/pdf" -> ".pdf";
      case "image/jpeg" -> ".jpg";
      case "image/png" -> ".png";
      case "image/webp" -> ".webp";
      default -> "";
    };
  }

  private static String formatLimit(long maxBytes) {
    if (maxBytes >= 1_048_576L && maxBytes % 1_048_576L == 0) {
      return (maxBytes / 1_048_576L) + " MB";
    }
    return (maxBytes / 1024) + " KB";
  }
}
