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

/** Valid Vietnamese mobile number (any format accepted by {@link ContactNormalizer}). */
@Documented
@Constraint(validatedBy = VietnamesePhoneNumber.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface VietnamesePhoneNumber {

  String message() default "Invalid Vietnamese mobile phone number";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validator implements ConstraintValidator<VietnamesePhoneNumber, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
      // Null/blank values are reported by @NotBlank.
      return value == null
          || value.isBlank()
          || ContactNormalizer.normalizePhoneNumber(value) != null;
    }
  }
}
