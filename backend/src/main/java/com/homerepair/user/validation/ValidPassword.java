package com.homerepair.user.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

/**
 * Password policy: at least {@value #MIN_LENGTH} characters and at most {@value #MAX_BYTES} UTF-8
 * bytes, which is the input limit of BCrypt (longer input would be rejected by the encoder).
 */
@Documented
@Constraint(validatedBy = ValidPassword.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPassword {

  int MIN_LENGTH = 8;
  int MAX_BYTES = 72;

  String message() default "Password must be at least 8 characters and at most 72 bytes";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validator implements ConstraintValidator<ValidPassword, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
      return value == null || isAcceptable(value);
    }

    public static boolean isAcceptable(String password) {
      return password.length() >= MIN_LENGTH && fitsBcryptLimit(password);
    }

    public static boolean fitsBcryptLimit(String password) {
      return password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }
  }
}
