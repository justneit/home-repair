package com.homerepair.auth.service;

import com.homerepair.auth.config.EmailVerificationProperties;
import com.homerepair.auth.entity.EmailVerification;
import com.homerepair.auth.repository.EmailVerificationRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.mail.EmailSender;
import com.homerepair.mail.EmailSender.EmailDeliveryException;
import com.homerepair.mail.EmailSender.EmailMessage;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.user.validation.ContactNormalizer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Proves that a registering user controls their email address: a 6-digit code is emailed, and a
 * correct code yields a single-use token that customer and worker registration must present. Codes
 * and tokens are stored only as SHA-256 hashes.
 */
@Service
public class EmailVerificationService {

  private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
  private static final int TOKEN_BYTES = 32;

  private final EmailVerificationRepository repository;
  private final UserRepository userRepository;
  private final EmailSender emailSender;
  private final EmailVerificationProperties properties;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public EmailVerificationService(
      EmailVerificationRepository repository,
      UserRepository userRepository,
      EmailSender emailSender,
      EmailVerificationProperties properties,
      Clock clock) {
    this.repository = repository;
    this.userRepository = userRepository;
    this.emailSender = emailSender;
    this.properties = properties;
    this.clock = clock;
  }

  public record CodeSent(String email, long expiresInSeconds, long resendAfterSeconds) {}

  public record EmailVerified(String verificationToken, long expiresInSeconds) {}

  /**
   * Emails a new code. Rejects addresses (and, if given, phone numbers) that are already
   * registered, and limits how often codes can be requested. If the email cannot be sent nothing is
   * stored.
   */
  @Transactional
  public CodeSent sendCode(String rawEmail, String rawPhoneNumber) {
    String email = ContactNormalizer.normalizeEmail(rawEmail);
    if (userRepository.existsByEmail(email)) {
      throw new ApiException(
          ErrorCode.EMAIL_ALREADY_EXISTS, Map.of("email", "Email address is already registered"));
    }
    String phone = ContactNormalizer.normalizePhoneNumber(rawPhoneNumber);
    if (phone != null && userRepository.existsByPhoneNumber(phone)) {
      throw new ApiException(
          ErrorCode.PHONE_NUMBER_ALREADY_EXISTS,
          Map.of("phoneNumber", "Phone number is already registered"));
    }

    Instant now = now();
    repository
        .findFirstByEmailOrderByCreatedAtDescIdDesc(email)
        .filter(last -> last.getCreatedAt().plus(properties.resendInterval()).isAfter(now))
        .ifPresent(last -> {
          throw new ApiException(ErrorCode.VERIFICATION_CODE_RATE_LIMITED);
        });
    if (repository.countByEmailAndCreatedAtAfter(email, now.minus(Duration.ofHours(1)))
        >= properties.maxCodesPerHour()) {
      throw new ApiException(ErrorCode.VERIFICATION_CODE_RATE_LIMITED);
    }

    String code = "%06d".formatted(random.nextInt(1_000_000));
    repository.save(
        EmailVerification.create(
            email, hash(email + ":" + code), now.plus(properties.codeTtl()), now));
    try {
      emailSender.send(
          new EmailMessage(email, "Mã xác thực Home Repair: " + code, body(code), code));
    } catch (EmailDeliveryException ex) {
      log.error("Sending the verification email failed", ex);
      throw new ApiException(ErrorCode.EMAIL_DELIVERY_FAILED);
    }
    return new CodeSent(
        email, properties.codeTtl().toSeconds(), properties.resendInterval().toSeconds());
  }

  /**
   * Checks the latest code for the email. Wrong guesses are counted (and kept even though the
   * request fails); after {@code maxAttempts} the code is unusable.
   */
  @Transactional(noRollbackFor = ApiException.class)
  public EmailVerified verifyCode(String rawEmail, String code) {
    String email = ContactNormalizer.normalizeEmail(rawEmail);
    Instant now = now();
    EmailVerification verification =
        repository
            .findLatestForUpdate(email)
            .orElseThrow(() -> new ApiException(ErrorCode.VERIFICATION_CODE_INVALID));
    if (verification.isVerified() || !verification.getExpiresAt().isAfter(now)) {
      throw new ApiException(ErrorCode.VERIFICATION_CODE_EXPIRED);
    }
    if (verification.getFailedAttempts() >= properties.maxAttempts()) {
      throw new ApiException(ErrorCode.VERIFICATION_CODE_ATTEMPTS_EXCEEDED);
    }
    if (!MessageDigest.isEqual(
        hash(email + ":" + code).getBytes(StandardCharsets.US_ASCII),
        verification.getCodeHash().getBytes(StandardCharsets.US_ASCII))) {
      verification.recordFailedAttempt();
      throw new ApiException(
          verification.getFailedAttempts() >= properties.maxAttempts()
              ? ErrorCode.VERIFICATION_CODE_ATTEMPTS_EXCEEDED
              : ErrorCode.VERIFICATION_CODE_INVALID);
    }

    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    verification.markVerified(hash(token), now.plus(properties.tokenTtl()), now);
    return new EmailVerified(token, properties.tokenTtl().toSeconds());
  }

  /**
   * Uses up a verification token during registration. Must run in the registration transaction, so
   * a registration that fails later gives the token back.
   *
   * @throws ApiException EMAIL_NOT_VERIFIED if the token is unknown, expired, used, or belongs to
   *     another email
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void consumeToken(String rawEmail, String token) {
    String email = ContactNormalizer.normalizeEmail(rawEmail);
    Instant now = now();
    EmailVerification verification =
        (token == null || token.isBlank()
                ? Optional.<EmailVerification>empty()
                : repository.findByTokenHashForUpdate(hash(token)))
            .filter(v -> v.getEmail().equals(email) && v.isTokenUsableAt(now))
            .orElseThrow(() ->
                new ApiException(
                    ErrorCode.EMAIL_NOT_VERIFIED,
                    Map.of("email", "Email address has not been verified")));
    verification.consume(now);
  }

  private String body(String code) {
    return """
    Xin chào,

    Mã xác thực email Home Repair của bạn là: %s

    Mã có hiệu lực trong %d phút. Không chia sẻ mã này với bất kỳ ai.
    Nếu bạn không yêu cầu đăng ký tài khoản, hãy bỏ qua email này.

    Home Repair
    """
        .formatted(code, properties.codeTtl().toMinutes());
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }

  static String hash(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 not available", ex);
    }
  }
}
