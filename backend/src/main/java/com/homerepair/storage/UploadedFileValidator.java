package com.homerepair.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates uploads by their content: the format is detected from magic bytes (the client's file
 * name and Content-Type are not trusted), the size is limited, and JPEG/PNG headers must parse to
 * sensible dimensions. Pixel data is never decoded, so oversized images cannot exhaust memory.
 */
@Component
public class UploadedFileValidator {

  public static final Set<FileKind> IMAGES = Set.of(FileKind.JPEG, FileKind.PNG, FileKind.WEBP);
  public static final Set<FileKind> IMAGES_AND_PDF =
      Set.of(FileKind.JPEG, FileKind.PNG, FileKind.WEBP, FileKind.PDF);

  static final int MIN_IMAGE_SIDE = 100;
  static final int MAX_IMAGE_SIDE = 12_000;
  private static final int MAX_FILENAME_LENGTH = 255;
  private static final Pattern UNSAFE_FILENAME_CHARS = Pattern.compile("[\\p{Cntrl}\"\\\\/:*?<>|]");

  private final long maxFileSize;

  public UploadedFileValidator(StorageProperties properties) {
    this.maxFileSize = properties.maxFileSize().toBytes();
  }

  /** A validated upload held in memory, ready to be stored. */
  public record ValidatedFile(byte[] content, FileKind kind, String originalFilename) {}

  /**
   * Validates one upload. On failure a message is added to {@code errors} under {@code field} and
   * {@code null} is returned, so that all problems of a request can be reported together.
   */
  public ValidatedFile validate(
      MultipartFile file, Set<FileKind> allowed, String field, Map<String, String> errors) {
    return validate(file, allowed, field, errors, maxFileSize);
  }

  /** Like {@link #validate} with a caller-specific size limit (e.g. for videos). */
  public ValidatedFile validate(
      MultipartFile file,
      Set<FileKind> allowed,
      String field,
      Map<String, String> errors,
      long maxFileSize) {
    if (file == null || file.isEmpty()) {
      errors.putIfAbsent(field, "File is required");
      return null;
    }
    if (file.getSize() > maxFileSize) {
      errors.putIfAbsent(field, "File must be at most " + maxFileSize / (1024 * 1024) + " MB");
      return null;
    }
    byte[] content;
    try {
      content = file.getBytes();
    } catch (IOException ex) {
      errors.putIfAbsent(field, "File could not be read");
      return null;
    }
    FileKind kind = FileKind.detect(content);
    if (kind == null || !allowed.contains(kind)) {
      errors.putIfAbsent(field, "File type must be one of: " + describe(allowed));
      return null;
    }
    if (!hasValidStructure(content, kind)) {
      errors.putIfAbsent(field, "File is damaged or the image is too small or too large");
      return null;
    }
    return new ValidatedFile(content, kind, sanitizeFilename(file.getOriginalFilename(), kind));
  }

  private static boolean hasValidStructure(byte[] content, FileKind kind) {
    return switch (kind) {
      case JPEG, PNG -> hasSensibleDimensions(content, kind);
      // RIFF size field (little endian) must match the actual length.
      case WEBP -> riffSize(content) + 8 == content.length;
      case PDF -> hasPdfTrailer(content);
      // Video frames are not decoded; the container header must at least be consistent.
      case MP4, MOV -> hasPlausibleFtypBox(content);
      case WEBM -> content.length > 64;
    };
  }

  private static boolean hasPlausibleFtypBox(byte[] content) {
    long size =
        (content[0] & 0xFFL) << 24
            | (content[1] & 0xFFL) << 16
            | (content[2] & 0xFFL) << 8
            | (content[3] & 0xFFL);
    return size >= 16 && size <= Math.min(content.length, 4096);
  }

  private static boolean hasPdfTrailer(byte[] content) {
    int length = Math.min(1024, content.length);
    return new String(content, content.length - length, length, StandardCharsets.ISO_8859_1)
        .contains("%%EOF");
  }

  private static boolean hasSensibleDimensions(byte[] content, FileKind kind) {
    try (ImageInputStream input =
        ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
      Iterator<ImageReader> readers = ImageIO.getImageReadersByMIMEType(kind.contentType());
      if (input == null || !readers.hasNext()) {
        return false;
      }
      ImageReader reader = readers.next();
      try {
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        return width >= MIN_IMAGE_SIDE
            && height >= MIN_IMAGE_SIDE
            && width <= MAX_IMAGE_SIDE
            && height <= MAX_IMAGE_SIDE;
      } finally {
        reader.dispose();
      }
    } catch (IOException | RuntimeException ex) {
      return false;
    }
  }

  private static long riffSize(byte[] content) {
    return (content[4] & 0xFFL)
        | (content[5] & 0xFFL) << 8
        | (content[6] & 0xFFL) << 16
        | (content[7] & 0xFFL) << 24;
  }

  /** Display name only; never used to build a filesystem path. */
  static String sanitizeFilename(String original, FileKind kind) {
    String name = original == null ? "" : original;
    name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
    name = UNSAFE_FILENAME_CHARS.matcher(name).replaceAll("_").trim();
    if (name.isEmpty() || name.chars().allMatch(c -> c == '.')) {
      name = "file." + kind.extension();
    }
    return name.length() > MAX_FILENAME_LENGTH
        ? name.substring(name.length() - MAX_FILENAME_LENGTH)
        : name;
  }

  private static String describe(Set<FileKind> kinds) {
    return kinds.stream().map(FileKind::name).sorted().collect(Collectors.joining(", "));
  }
}
