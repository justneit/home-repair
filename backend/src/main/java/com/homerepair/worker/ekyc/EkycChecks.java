package com.homerepair.worker.ekyc;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.worker.ekyc.EkycProvider.Declared;
import com.homerepair.worker.ekyc.EkycProvider.IdCard;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The {@code worker_ekyc_checks} table: results and the queue of the background job. */
@Repository
public class EkycChecks {
  /** A check that runs longer was interrupted (e.g. by a restart) and is tried again. */
  static final Duration LEASE = Duration.ofMinutes(5);

  private final JdbcClient db;

  EkycChecks(JdbcClient db) {
    this.db = db;
  }

  /** A claimed check. Results are only saved while this attempt still owns the row. */
  record Claim(
      long id,
      int attempt,
      EkycProperties.Provider provider,
      Declared declared,
      Map<String, String> storageKeys) {}

  public void enqueue(long applicationId, EkycProperties.Provider provider, Instant now) {
    db.sql(
            """
            INSERT INTO worker_ekyc_checks (application_id, provider, status, next_attempt_at, created_at)
            VALUES (?, ?, 'QUEUED', ?, ?)
            """)
        .params(applicationId, provider.name(), DatabaseUtc.write(now), DatabaseUtc.write(now))
        .update();
  }

  public Optional<EkycCheckResponse> find(long applicationId) {
    return db.sql("SELECT * FROM worker_ekyc_checks WHERE application_id = ?")
        .param(applicationId)
        .query((rs, row) ->
            new EkycCheckResponse(
                EkycStatus.valueOf(rs.getString("status")),
                rs.getString("outcome") == null
                    ? null
                    : EkycOutcome.valueOf(rs.getString("outcome")),
                issues(rs.getString("issues")),
                "MOCK".equals(rs.getString("provider")),
                rs.getString("id_number_last4"),
                rs.getString("ocr_full_name"),
                rs.getObject("ocr_date_of_birth", LocalDate.class),
                rs.getObject("ocr_expiry_date", LocalDate.class),
                rs.getBigDecimal("face_similarity"),
                DatabaseUtc.read(rs, "completed_at")))
        .optional();
  }

  /** Stops an unfinished check once the administrator decided, so it costs nothing more. */
  public void cancelUnfinished(long applicationId) {
    db.sql(
            """
            UPDATE worker_ekyc_checks SET status = 'CANCELLED'
            WHERE application_id = ? AND status IN ('QUEUED', 'RUNNING')
            """)
        .param(applicationId)
        .update();
  }

  /** Queues a failed check of a pending application again; false if there is none. */
  public boolean retryFailed(long applicationId, EkycProperties.Provider provider, Instant now) {
    return db.sql(
                """
                UPDATE worker_ekyc_checks c
                JOIN worker_verification_applications a ON a.id = c.application_id
                SET c.status = 'QUEUED', c.attempts = 0, c.provider = ?, c.next_attempt_at = ?
                WHERE c.application_id = ? AND c.status = 'FAILED' AND a.status = 'PENDING'
                """)
            .params(provider.name(), DatabaseUtc.write(now), applicationId)
            .update()
        == 1;
  }

  /** Claims the oldest due check, or empty if there is nothing to do or the daily limit is hit. */
  Optional<Claim> claim(Instant now, int maxAttempts, int maxPerDay) {
    var time = DatabaseUtc.write(now);
    var stale = DatabaseUtc.write(now.minus(LEASE));
    db.sql(
            """
            UPDATE worker_ekyc_checks SET status = 'FAILED'
            WHERE status = 'RUNNING' AND last_attempt_at < ? AND attempts >= ?
            """)
        .params(stale, maxAttempts)
        .update();
    long today =
        db.sql("SELECT COUNT(*) FROM worker_ekyc_checks WHERE last_attempt_at > ?")
            .param(DatabaseUtc.write(now.minus(Duration.ofDays(1))))
            .query(Long.class)
            .single();
    if (today >= maxPerDay) return Optional.empty();
    Optional<Long> due =
        db.sql(
                """
                SELECT id FROM worker_ekyc_checks
                WHERE (status = 'QUEUED' AND next_attempt_at <= ?)
                   OR (status = 'RUNNING' AND last_attempt_at < ?)
                ORDER BY next_attempt_at, id LIMIT 1
                """)
            .params(time, stale)
            .query(Long.class)
            .optional();
    if (due.isEmpty()) return Optional.empty();
    // Conditional, so several instances never run the same attempt.
    int claimed =
        db.sql(
                """
                UPDATE worker_ekyc_checks
                SET status = 'RUNNING', attempts = attempts + 1, last_attempt_at = ?
                WHERE id = ? AND ((status = 'QUEUED' AND next_attempt_at <= ?)
                               OR (status = 'RUNNING' AND last_attempt_at < ?))
                """)
            .params(time, due.get(), time, stale)
            .update();
    return claimed == 0 ? Optional.empty() : Optional.of(load(due.get()));
  }

  private Claim load(long id) {
    Map<String, String> keys =
        db
            .sql(
                """
                SELECT d.document_type, d.storage_key FROM worker_verification_documents d
                JOIN worker_ekyc_checks c ON c.application_id = d.application_id
                WHERE c.id = ? AND d.document_type IN ('ID_CARD_FRONT', 'ID_CARD_BACK', 'FACE_PHOTO')
                """)
            .param(id)
            .query((rs, row) -> Map.entry(rs.getString(1), rs.getString(2)))
            .list()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    return db.sql(
            """
            SELECT c.attempts, c.provider, a.worker_profile_id, a.full_name, a.date_of_birth
            FROM worker_ekyc_checks c
            JOIN worker_verification_applications a ON a.id = c.application_id
            WHERE c.id = ?
            """)
        .param(id)
        .query((rs, row) ->
            new Claim(
                id,
                rs.getInt("attempts"),
                EkycProperties.Provider.valueOf(rs.getString("provider")),
                new Declared(
                    rs.getLong("worker_profile_id"),
                    rs.getString("full_name"),
                    rs.getObject("date_of_birth", LocalDate.class)),
                keys))
        .single();
  }

  boolean usedByAnotherWorker(String idNumberHash, Claim claim) {
    return db.sql(
                """
                SELECT COUNT(*) FROM worker_ekyc_checks c
                JOIN worker_verification_applications a ON a.id = c.application_id
                WHERE c.id_number_hash = ? AND c.provider = ? AND a.worker_profile_id <> ?
                """)
            .params(idNumberHash, claim.provider().name(), claim.declared().workerProfileId())
            .query(Long.class)
            .single()
        > 0;
  }

  void complete(
      Claim claim,
      Collection<EkycIssue> issues,
      IdCard card,
      String idNumberHash,
      BigDecimal similarity,
      Instant now) {
    String number = card == null ? null : card.number();
    db.sql(
            """
            UPDATE worker_ekyc_checks
            SET status = 'COMPLETED', outcome = :outcome, issues = :issues, id_number_hash = :hash,
                id_number_last4 = :last4, ocr_full_name = :name, ocr_date_of_birth = :dob,
                ocr_expiry_date = :expiry, face_similarity = :similarity, completed_at = :now
            WHERE id = :id AND status = 'RUNNING' AND attempts = :attempt
            """)
        .param("outcome", EkycEvaluator.outcome(issues).name())
        .param("issues", issues.stream().map(Enum::name).collect(Collectors.joining(",")))
        .param("hash", idNumberHash)
        .param("last4", number == null ? null : number.substring(Math.max(0, number.length() - 4)))
        .param("name", card == null ? null : truncate(card.fullName()))
        .param("dob", card == null ? null : card.dateOfBirth())
        .param("expiry", card == null ? null : card.expiryDate())
        .param("similarity", similarity)
        .param("now", DatabaseUtc.write(now))
        .param("id", claim.id())
        .param("attempt", claim.attempt())
        .update();
  }

  /** {@code retryAt} null gives up. */
  void fail(Claim claim, Instant retryAt) {
    db.sql(
            """
            UPDATE worker_ekyc_checks
            SET status = :status, next_attempt_at = COALESCE(:retryAt, next_attempt_at)
            WHERE id = :id AND status = 'RUNNING' AND attempts = :attempt
            """)
        .param("status", retryAt == null ? "FAILED" : "QUEUED")
        .param("retryAt", retryAt == null ? null : DatabaseUtc.write(retryAt))
        .param("id", claim.id())
        .param("attempt", claim.attempt())
        .update();
  }

  private static String truncate(String value) {
    return value == null || value.length() <= 100 ? value : value.substring(0, 100);
  }

  private static List<EkycIssue> issues(String value) {
    return value.isEmpty()
        ? List.of()
        : Arrays.stream(value.split(",")).map(EkycIssue::valueOf).toList();
  }
}
