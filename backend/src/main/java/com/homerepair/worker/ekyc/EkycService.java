package com.homerepair.worker.ekyc;

import com.homerepair.storage.FileKind;
import com.homerepair.storage.FileStorageService;
import com.homerepair.worker.ekyc.EkycChecks.Claim;
import com.homerepair.worker.ekyc.EkycProvider.Evidence;
import com.homerepair.worker.ekyc.EkycProvider.IdCard;
import com.homerepair.worker.ekyc.EkycProvider.Media;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Runs queued identity checks. No database transaction is open while the provider is called, and
 * neither the identity number nor provider responses are ever logged.
 */
@Service
public class EkycService {
  private static final Logger log = LoggerFactory.getLogger(EkycService.class);
  private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Duration RETRY_DELAY = Duration.ofMinutes(1);

  private final EkycProperties properties;
  private final EkycChecks checks;
  private final FileStorageService storage;
  private final Clock clock;
  private final EkycProvider provider;

  @Autowired
  EkycService(
      EkycProperties properties, EkycChecks checks, FileStorageService storage, Clock clock) {
    this(properties, checks, storage, clock, provider(properties));
  }

  EkycService(
      EkycProperties properties,
      EkycChecks checks,
      FileStorageService storage,
      Clock clock,
      EkycProvider provider) {
    this.properties = properties;
    this.checks = checks;
    this.storage = storage;
    this.clock = clock;
    this.provider = provider;
  }

  private static EkycProvider provider(EkycProperties properties) {
    return switch (properties.provider()) {
      case VNPT -> new VnptEkycProvider(properties);
      case MOCK -> new MockEkycProvider(properties.mockOutcome());
      case OFF -> null;
    };
  }

  public boolean enabled() {
    return provider != null;
  }

  /** Must run in the transaction that creates the application. */
  public void enqueue(long applicationId) {
    if (enabled()) checks.enqueue(applicationId, properties.provider(), now());
  }

  public boolean retryFailed(long applicationId) {
    return enabled() && checks.retryFailed(applicationId, properties.provider(), now());
  }

  /** Runs the next due check; false if there was none. */
  public boolean runNext() {
    if (!enabled()) return false;
    var claimed = checks.claim(now(), properties.maxAttempts(), properties.maxChecksPerDay());
    claimed.ifPresent(this::run);
    return claimed.isPresent();
  }

  private void run(Claim claim) {
    try {
      if (claim.provider() != properties.provider()) {
        throw new EkycProviderException("The eKYC provider changed since submission", false);
      }
      Evidence evidence =
          provider.check(
              new EkycProvider.Request(
                  claim.declared(),
                  media(claim, "ID_CARD_FRONT"),
                  media(claim, "ID_CARD_BACK"),
                  media(claim, "FACE_PHOTO")));
      IdCard card = evidence.front();
      String hash = card == null || card.number() == null ? null : hash(card.number());
      Set<EkycIssue> issues =
          EkycEvaluator.evaluate(
              claim.declared(),
              evidence,
              hash != null && checks.usedByAnotherWorker(hash, claim),
              LocalDate.now(clock.withZone(BUSINESS_ZONE)));
      checks.complete(claim, issues, card, hash, evidence.face().similarity(), now());
    } catch (EkycProviderException ex) {
      boolean retry = ex.retryable() && claim.attempt() < properties.maxAttempts();
      log.warn(
          "eKYC check {} attempt {} failed ({}): {}",
          claim.id(),
          claim.attempt(),
          retry ? "will retry" : "giving up",
          ex.getMessage());
      checks.fail(claim, retry ? now().plus(RETRY_DELAY.multipliedBy(claim.attempt())) : null);
    } catch (RuntimeException ex) {
      log.error("eKYC check {} failed unexpectedly: {}", claim.id(), ex.getClass().getSimpleName());
      checks.fail(claim, null);
    }
  }

  private Media media(Claim claim, String type) {
    String key = claim.storageKeys().get(type);
    if (key == null) throw new EkycProviderException("Missing document " + type, false);
    byte[] content = storage.read(key);
    return new Media(content, FileKind.detect(content));
  }

  private String hash(String idNumber) {
    String secret = properties.idHashSecret();
    if (secret == null || secret.isBlank()) secret = "mock-results-only";
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(idNumber.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
