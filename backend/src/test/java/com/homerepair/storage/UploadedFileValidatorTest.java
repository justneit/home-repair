package com.homerepair.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.support.WorkerFixtures;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

class UploadedFileValidatorTest {

  private final UploadedFileValidator validator =
      new UploadedFileValidator(new StorageProperties("unused", DataSize.ofKilobytes(64)));
  private final Map<String, String> errors = new LinkedHashMap<>();

  @Test
  void acceptsRealImagesRegardlessOfDeclaredType() {
    MockMultipartFile png =
        new MockMultipartFile(
            "f", "photo.jpg", "application/octet-stream", WorkerFixtures.image("png", "x"));

    var result = validator.validate(png, UploadedFileValidator.IMAGES, "f", errors);

    assertThat(errors).isEmpty();
    assertThat(result.kind()).isEqualTo(FileKind.PNG);
  }

  @Test
  void rejectsContentThatIsNotAnAllowedFormat() {
    assertThat(
            validator.validate(
                WorkerFixtures.fakeImage("f"), UploadedFileValidator.IMAGES, "f", errors))
        .isNull();
    assertThat(
            validator.validate(WorkerFixtures.pdf("g"), UploadedFileValidator.IMAGES, "g", errors))
        .as("PDF only where allowed")
        .isNull();
    assertThat(errors).containsOnlyKeys("f", "g");
    assertThat(
            validator.validate(
                WorkerFixtures.pdf("h"), UploadedFileValidator.IMAGES_AND_PDF, "h", errors))
        .isNotNull();
  }

  @Test
  void rejectsTruncatedOrTinyImagesAndOversizedFiles() {
    byte[] png = WorkerFixtures.image("png", "x");
    byte[] truncated = Arrays.copyOf(png, 20);
    MockMultipartFile tiny = new MockMultipartFile("tiny", "t.png", "image/png", tinyPng());

    validator.validate(
        new MockMultipartFile("cut", "c.png", "image/png", truncated),
        UploadedFileValidator.IMAGES,
        "cut",
        errors);
    validator.validate(tiny, UploadedFileValidator.IMAGES, "tiny", errors);
    validator.validate(
        new MockMultipartFile("big", "b.png", "image/png", new byte[70 * 1024]),
        UploadedFileValidator.IMAGES,
        "big",
        errors);
    validator.validate(null, UploadedFileValidator.IMAGES, "missing", errors);

    assertThat(errors).containsOnlyKeys("cut", "tiny", "big", "missing");
  }

  @Test
  void sanitizesDisplayFilenames() {
    assertThat(UploadedFileValidator.sanitizeFilename("../../etc/passwd", FileKind.PNG))
        .isEqualTo("passwd");
    assertThat(UploadedFileValidator.sanitizeFilename("C:\\temp\\a<b>.jpg", FileKind.JPEG))
        .isEqualTo("a_b_.jpg");
    assertThat(UploadedFileValidator.sanitizeFilename("..", FileKind.PDF)).isEqualTo("file.pdf");
    assertThat(UploadedFileValidator.sanitizeFilename(null, FileKind.WEBP)).isEqualTo("file.webp");
  }

  private static byte[] tinyPng() {
    BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try {
      ImageIO.write(image, "png", out);
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
    return out.toByteArray();
  }
}
