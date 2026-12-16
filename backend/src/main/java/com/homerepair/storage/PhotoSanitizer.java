package com.homerepair.storage;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

public final class PhotoSanitizer {
  private PhotoSanitizer() {}

  public static ValidatedFile publicProfilePhoto(byte[] content) {
    FileKind kind = FileKind.detect(content);
    if (kind == FileKind.WEBP) {
      return new ValidatedFile(WebpPublicImage.stripMetadata(content), kind, "photo.webp");
    }
    if (kind == FileKind.JPEG || kind == FileKind.PNG) {
      return png(content, kind, 512, "photo");
    }
    throw new IllegalArgumentException("Unsupported profile photo");
  }

  /**
   * Removes metadata (e.g. GPS location) from an uploaded photo: WebP chunks are filtered, JPEG and
   * PNG are re-encoded as PNG with at most {@code maxSide} pixels per side.
   */
  public static ValidatedFile withoutMetadata(
      byte[] content, FileKind kind, int maxSide, String field) {
    if (kind == FileKind.WEBP) {
      try {
        return new ValidatedFile(WebpPublicImage.stripMetadata(content), kind, "photo.webp");
      } catch (IllegalArgumentException ex) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR,
            Map.of(field, "Không đọc được ảnh. Vui lòng chọn ảnh khác."));
      }
    }
    return png(content, kind, maxSide, field);
  }

  public static ValidatedFile png(byte[] content, FileKind kind, int maxSide, String field) {
    // Decode only sampled pixels, then re-encode without the original metadata or filename.
    try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content));
        var output = new ByteArrayOutputStream()) {
      var reader = ImageIO.getImageReadersByMIMEType(kind.contentType()).next();
      try {
        reader.setInput(input, true, true);
        int side = Math.max(reader.getWidth(0), reader.getHeight(0));
        int sample = Math.ceilDiv(side, maxSide);
        var params = reader.getDefaultReadParam();
        params.setSourceSubsampling(sample, sample, 0, 0);
        if (ImageIO.write(reader.read(0, params), "png", output)) {
          return new ValidatedFile(output.toByteArray(), FileKind.PNG, "photo.png");
        }
      } finally {
        reader.dispose();
      }
    } catch (IOException | RuntimeException ex) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of(field, "Không đọc được ảnh. Vui lòng chọn ảnh khác."));
    }
    throw new ApiException(
        ErrorCode.VALIDATION_ERROR, Map.of(field, "Không đọc được ảnh. Vui lòng chọn ảnh khác."));
  }
}
