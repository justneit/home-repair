package com.homerepair.user.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.user.validation.ContactNormalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  private static final String EMAIL_CONSTRAINT = "uk_users_email";
  private static final String PHONE_CONSTRAINT = "uk_users_phone_number";

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
  }

  /**
   * Creates an ACTIVE account. Inputs are normalized here, the password is hashed, and duplicate
   * emails/phone numbers are rejected — also when two requests race past the existence checks, in
   * which case the database unique constraints decide.
   */
  @Transactional
  public User createUser(
      String fullName, String email, String phoneNumber, String rawPassword, Role role) {
    return insert(
        fullName,
        email,
        phoneNumber,
        (name, mail, phone) ->
            User.create(name, mail, phone, passwordEncoder.encode(rawPassword), role));
  }

  /** Creates an ACTIVE CUSTOMER account without password, linked to a Google account. */
  @Transactional
  public User createGoogleCustomer(
      String fullName, String email, String phoneNumber, String googleSubject) {
    return insert(
        fullName,
        email,
        phoneNumber,
        (name, mail, phone) -> User.createFromGoogle(name, mail, phone, googleSubject));
  }

  @Transactional(readOnly = true)
  public Optional<User> findByGoogleSubject(String googleSubject) {
    return userRepository.findByGoogleSubject(googleSubject);
  }

  private interface UserFactory {
    User create(String fullName, String normalizedEmail, String normalizedPhone);
  }

  private User insert(String fullName, String email, String phoneNumber, UserFactory factory) {
    String normalizedEmail = ContactNormalizer.normalizeEmail(email);
    String normalizedPhone = ContactNormalizer.normalizePhoneNumber(phoneNumber);
    if (normalizedPhone == null) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("phoneNumber", "Invalid Vietnamese mobile phone number"));
    }
    if (userRepository.existsByEmail(normalizedEmail)) {
      throw emailTaken();
    }
    if (userRepository.existsByPhoneNumber(normalizedPhone)) {
      throw phoneTaken();
    }

    User user =
        factory.create(
            ContactNormalizer.normalizeFullName(fullName), normalizedEmail, normalizedPhone);
    try {
      return userRepository.saveAndFlush(user);
    } catch (DataIntegrityViolationException ex) {
      String detail =
          String.valueOf(ex.getMostSpecificCause().getMessage()).toLowerCase(Locale.ROOT);
      if (detail.contains(EMAIL_CONSTRAINT)) {
        throw emailTaken();
      }
      if (detail.contains(PHONE_CONSTRAINT)) {
        throw phoneTaken();
      }
      throw ex;
    }
  }

  @Transactional
  public void updateContact(User user, String fullName, String phoneNumber) {
    user.changeFullName(ContactNormalizer.normalizeFullName(fullName));
    updatePhone(user, phoneNumber);
  }

  @Transactional
  public void updatePhone(User user, String phoneNumber) {
    String phone = ContactNormalizer.normalizePhoneNumber(phoneNumber);
    if (phone == null) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("phoneNumber", "Số điện thoại không hợp lệ."));
    }
    if (userRepository.existsByPhoneNumberAndIdNot(phone, user.getId())) {
      throw phoneTaken();
    }
    user.changePhoneNumber(phone);
    try {
      userRepository.flush();
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage())
          .toLowerCase(Locale.ROOT)
          .contains(PHONE_CONSTRAINT)) {
        throw phoneTaken();
      }
      throw ex;
    }
  }

  @Transactional(readOnly = true)
  public Optional<User> findById(Long id) {
    return userRepository.findById(id);
  }

  @Transactional(readOnly = true)
  public Optional<User> findByEmail(String email) {
    return userRepository.findByEmail(ContactNormalizer.normalizeEmail(email));
  }

  private static ApiException emailTaken() {
    return new ApiException(
        ErrorCode.EMAIL_ALREADY_EXISTS, Map.of("email", "Email address is already registered"));
  }

  private static ApiException phoneTaken() {
    return new ApiException(
        ErrorCode.PHONE_NUMBER_ALREADY_EXISTS,
        Map.of("phoneNumber", "Phone number is already registered"));
  }
}
