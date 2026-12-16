package com.homerepair.user.validation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalizes contact data before it is stored or compared, so that lookups and unique constraints
 * behave consistently.
 */
public final class ContactNormalizer {

  /** Separators users commonly type inside phone numbers. */
  private static final Pattern PHONE_SEPARATORS = Pattern.compile("[\\s.\\-()]");

  /** Vietnamese mobile number in national format: 0 + carrier prefix (3, 5, 7, 8, 9) + 8 digits. */
  private static final Pattern VN_MOBILE = Pattern.compile("^0[35789]\\d{8}$");

  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  private ContactNormalizer() {}

  public static String normalizeEmail(String email) {
    return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
  }

  public static String normalizeFullName(String fullName) {
    return fullName == null ? null : WHITESPACE.matcher(fullName.trim()).replaceAll(" ");
  }

  /**
   * Converts {@code +84 90 123 4567}, {@code 84901234567} or {@code 090.123.4567} to {@code
   * 0901234567}.
   *
   * @return the normalized number, or {@code null} if it is not a valid Vietnamese mobile number
   */
  public static String normalizePhoneNumber(String phoneNumber) {
    if (phoneNumber == null) {
      return null;
    }
    String digits = PHONE_SEPARATORS.matcher(phoneNumber.trim()).replaceAll("");
    if (digits.startsWith("+84")) {
      digits = "0" + digits.substring(3);
    } else if (digits.startsWith("84") && digits.length() == 11) {
      digits = "0" + digits.substring(2);
    }
    return VN_MOBILE.matcher(digits).matches() ? digits : null;
  }
}
