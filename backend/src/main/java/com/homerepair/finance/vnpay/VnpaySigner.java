package com.homerepair.finance.vnpay;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * VNPay 2.1.0 signatures: HMAC-SHA512 over the query string of the {@code vnp_*} parameters sorted
 * by name, keys and values URL-encoded (US-ASCII, as in VNPay's Java sample), empty values skipped;
 * and over pipe-joined field values for the merchant API (querydr, refund).
 */
public final class VnpaySigner {

  private VnpaySigner() {}

  public static String hmacSha512(String secret, String data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA512");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
      throw new IllegalStateException(ex);
    }
  }

  /** Sorted, encoded {@code key=value&...} of the non-empty vnp_ parameters except the hash. */
  public static String canonical(Map<String, String> params) {
    return new TreeMap<>(params)
        .entrySet().stream()
            .filter(e -> e.getKey().startsWith("vnp_"))
            .filter(e -> !e.getKey().equals("vnp_SecureHash"))
            .filter(e -> !e.getKey().equals("vnp_SecureHashType"))
            .filter(e -> e.getValue() != null && !e.getValue().isEmpty())
            .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
            .collect(Collectors.joining("&"));
  }

  public static String sign(String secret, Map<String, String> params) {
    return hmacSha512(secret, canonical(params));
  }

  /** Constant-time verification of {@code vnp_SecureHash}. */
  public static boolean verify(String secret, Map<String, String> params) {
    String provided = params.get("vnp_SecureHash");
    if (provided == null || provided.isBlank()) return false;
    String expected = sign(secret, params);
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.US_ASCII),
        provided.toLowerCase().getBytes(StandardCharsets.US_ASCII));
  }

  /** Checksum of a merchant API message: the values joined with "|". */
  public static String pipe(String secret, String... values) {
    String data =
        java.util.Arrays.stream(values)
            .map(v -> v == null ? "" : v)
            .collect(Collectors.joining("|"));
    return hmacSha512(secret, data);
  }

  public static boolean equalsHash(String expected, String provided) {
    return provided != null
        && MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.US_ASCII),
            provided.toLowerCase().getBytes(StandardCharsets.US_ASCII));
  }

  static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.US_ASCII);
  }
}
