package com.homerepair.storage;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Copies the rendering chunks of a WebP image, discarding metadata and unknown chunks. */
final class WebpPublicImage {
  private static final int HEADER = 12;
  private static final int CHUNK_HEADER = 8;
  private static final int FRAME_HEADER = 16;
  private static final Set<String> PIXELS = Set.of("VP8 ", "VP8L", "ALPH");

  private WebpPublicImage() {}

  static byte[] stripMetadata(byte[] data) {
    var input = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
    if (FileKind.detect(data) != FileKind.WEBP || input.getInt(4) != data.length - CHUNK_HEADER) {
      throw invalid();
    }
    var output = new ByteArrayOutputStream(data.length);
    output.write(data, 0, HEADER);
    boolean hasImage = false;
    for (int offset = HEADER; offset < data.length; ) {
      Chunk chunk = read(input, offset, data.length);
      if (PIXELS.contains(chunk.type()) || chunk.type().equals("ANIM")) {
        output.write(data, offset, chunk.end() - offset);
      } else if (chunk.type().equals("VP8X")) {
        if (chunk.size() != 10) {
          throw invalid();
        }
        output.write(data, offset, CHUNK_HEADER);
        output.write(
            data[offset + CHUNK_HEADER] & 0x12); // Preserve only alpha and animation flags.
        output.write(new byte[3], 0, 3);
        output.write(data, offset + CHUNK_HEADER + 4, 6);
      } else if (chunk.type().equals("ANMF")) {
        writeFrame(input, output, offset, chunk);
      }
      hasImage |= Set.of("VP8 ", "VP8L", "ANMF").contains(chunk.type());
      offset = chunk.end();
    }
    if (!hasImage) {
      throw invalid();
    }
    byte[] result = output.toByteArray();
    ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.length - CHUNK_HEADER);
    return result;
  }

  private static void writeFrame(
      ByteBuffer input, ByteArrayOutputStream output, int offset, Chunk frame) {
    if (frame.size() < FRAME_HEADER) {
      throw invalid();
    }
    int start = offset + CHUNK_HEADER;
    int end = start + frame.size();
    byte[] data = input.array();
    var pixels = new ByteArrayOutputStream();
    for (int cursor = start + FRAME_HEADER; cursor < end; ) {
      Chunk chunk = read(input, cursor, end);
      if (PIXELS.contains(chunk.type())) {
        pixels.write(data, cursor, chunk.end() - cursor);
      }
      cursor = chunk.end();
    }
    if (pixels.size() == 0) {
      throw invalid();
    }
    output.write(data, offset, 4);
    byte[] length =
        ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(FRAME_HEADER + pixels.size())
            .array();
    output.write(length, 0, length.length);
    output.write(data, start, FRAME_HEADER);
    byte[] pixelData = pixels.toByteArray();
    output.write(pixelData, 0, pixelData.length);
  }

  private static Chunk read(ByteBuffer input, int offset, int limit) {
    if (limit - offset < CHUNK_HEADER) {
      throw invalid();
    }
    int size = input.getInt(offset + 4);
    long paddedSize = size + (size & 1L);
    if (size < 0 || paddedSize > limit - offset - CHUNK_HEADER) {
      throw invalid();
    }
    return new Chunk(
        new String(input.array(), offset, 4, StandardCharsets.US_ASCII),
        size,
        offset + CHUNK_HEADER + (int) paddedSize);
  }

  private static IllegalArgumentException invalid() {
    return new IllegalArgumentException("Malformed WebP container");
  }

  private record Chunk(String type, int size, int end) {}
}
