package com.homerepair.user.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ContactNormalizerTest {

  @ParameterizedTest
  @ValueSource(
      strings = {"0901234567", "090 123 4567", "090.123.4567", "+84901234567", "84901234567"})
  void normalizesVietnameseMobileNumbers(String input) {
    assertThat(ContactNormalizer.normalizePhoneNumber(input)).isEqualTo("0901234567");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "123", "0101234567", "09012345678", "+1 202 555 0100", "abcdefghij"})
  void rejectsInvalidPhoneNumbers(String input) {
    assertThat(ContactNormalizer.normalizePhoneNumber(input)).isNull();
  }

  @Test
  void normalizesEmailAndName() {
    assertThat(ContactNormalizer.normalizeEmail("  User@Example.COM "))
        .isEqualTo("user@example.com");
    assertThat(ContactNormalizer.normalizeFullName("  Nguyen   Van  A ")).isEqualTo("Nguyen Van A");
  }

  @Test
  void passwordPolicyCountsUtf8Bytes() {
    assertThat(ValidPassword.Validator.isAcceptable("short")).isFalse();
    assertThat(ValidPassword.Validator.isAcceptable("a".repeat(72))).isTrue();
    assertThat(ValidPassword.Validator.isAcceptable("a".repeat(73))).isFalse();
    // 25 Vietnamese characters of 3 bytes each = 75 bytes
    assertThat(ValidPassword.Validator.isAcceptable("ệ".repeat(25))).isFalse();
  }
}
