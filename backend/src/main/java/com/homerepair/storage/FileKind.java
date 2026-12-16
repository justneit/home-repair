package com.homerepair.storage;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/** File formats accepted for upload, recognized by their content (magic bytes), not their name. */
public enum FileKind {
  JPEG("image/jpeg", "jpg"),
  PNG("image/png", "png"),
  WEBP("image/webp", "webp"),
  PDF("application/pdf", "pdf"),
  MP4("video/mp4", "mp4"),
  MOV("video/quicktime", "mov"),
  WEBM("video/webm", "webm");

  /** ISO base media brands accepted as MP4 video (excludes HEIF/AVIF still images). */
  private static final Set<String> MP4_BRANDS =
      Set.of(
          "isom", "iso2", "iso4", "iso5", "iso6", "mp41", "mp42", "avc1", "M4V ", "dash", "3gp4",
          "3gp5", "3gp6", "3g2a");

  private final String contentType;
  private final String extension;

  FileKind(String contentType, String extension) {
    this.contentType = contentType;
    this.extension = extension;
  }

  public String contentType() {
    return contentType;
  }

  public String extension() {
    return extension;
  }

  public boolean isImage() {
    return this == JPEG || this == PNG || this == WEBP;
  }

  public boolean isVideo() {
    return this == MP4 || this == MOV || this == WEBM;
  }

  /** Detects the format from the first bytes of the content, or {@code null} if unsupported. */
  public static FileKind detect(byte[] content) {
    if (startsWith(content, 0, 0xFF, 0xD8, 0xFF)) {
      return JPEG;
    }
    if (startsWith(content, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
      return PNG;
    }
    if (startsWith(content, 0, 'R', 'I', 'F', 'F') && startsWith(content, 8, 'W', 'E', 'B', 'P')) {
      return WEBP;
    }
    if (startsWith(content, 0, '%', 'P', 'D', 'F', '-')) {
      return PDF;
    }
    if (startsWith(content, 4, 'f', 't', 'y', 'p') && content.length >= 12) {
      String brand = new String(content, 8, 4, StandardCharsets.US_ASCII);
      if (brand.equals("qt  ")) {
        return MOV;
      }
      return MP4_BRANDS.contains(brand) ? MP4 : null;
    }
    if (startsWith(content, 0, 0x1A, 0x45, 0xDF, 0xA3) && hasWebmDocType(content)) {
      return WEBM;
    }
    return null;
  }

  private static boolean hasWebmDocType(byte[] content) {
    int length = Math.min(64, content.length);
    return new String(content, 0, length, StandardCharsets.ISO_8859_1).contains("webm");
  }

  private static boolean startsWith(byte[] content, int offset, int... signature) {
    if (content.length < offset + signature.length) {
      return false;
    }
    for (int i = 0; i < signature.length; i++) {
      if ((content[offset + i] & 0xFF) != signature[i]) {
        return false;
      }
    }
    return true;
  }
}
