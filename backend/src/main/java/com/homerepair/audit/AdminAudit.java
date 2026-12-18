package com.homerepair.audit;

import com.homerepair.common.persistence.DatabaseUtc;
import java.time.Clock;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only central audit log of administrative actions ({@code admin_audit_logs}). Records are
 * written in the transaction of the action, so a rolled back action leaves no record. There is no
 * update or delete path in the application.
 *
 * <p>Values are sanitized before they are stored: long digit sequences (bank accounts, identity
 * numbers, phone numbers) keep only their last four digits and email addresses are masked, so the
 * log never becomes a copy of personal or financial data.
 */
@Component
public class AdminAudit {

  /** Functional area of a record (filter in the audit screen). */
  public enum Category {
    ACCOUNT,
    VERIFICATION,
    CATEGORY,
    BOOKING,
    DISPUTE,
    FINANCE,
    REVIEW,
    POLICY,
    EVIDENCE
  }

  /** One audit record. {@code before}/{@code after} are short human-readable summaries. */
  public record Entry(
      long adminId,
      String action,
      Category category,
      String resourceType,
      Long resourceId,
      String reason,
      String before,
      String after,
      String outcome) {

    public static Entry of(
        long adminId, String action, Category category, String resourceType, Long resourceId) {
      return new Entry(
          adminId, action, category, resourceType, resourceId, null, null, null, "SUCCESS");
    }

    public Entry reason(String value) {
      return new Entry(
          adminId, action, category, resourceType, resourceId, value, before, after, outcome);
    }

    public Entry change(String beforeValue, String afterValue) {
      return new Entry(
          adminId,
          action,
          category,
          resourceType,
          resourceId,
          reason,
          beforeValue,
          afterValue,
          outcome);
    }

    public Entry outcome(String value) {
      return new Entry(
          adminId, action, category, resourceType, resourceId, reason, before, after, value);
    }
  }

  private static final Pattern DIGITS = Pattern.compile("\\d{9,}");
  private static final Pattern EMAIL =
      Pattern.compile("([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");

  private final JdbcClient db;
  private final Clock clock;

  public AdminAudit(JdbcClient db, Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  @Transactional(propagation = Propagation.REQUIRED)
  public void record(Entry entry) {
    record(entry, "ADMIN");
  }

  /** Records an entry produced by another module's audit trail ({@code source}). */
  @Transactional(propagation = Propagation.REQUIRED)
  public void record(Entry entry, String source) {
    db.sql(
            """
            INSERT INTO admin_audit_logs
              (admin_id, actor_role, action, category, resource_type, resource_id, reason,
               before_value, after_value, outcome, source, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
            """)
        .params(
            entry.adminId(),
            "ADMIN",
            truncate(entry.action(), 60),
            entry.category().name(),
            truncate(entry.resourceType(), 40),
            entry.resourceId(),
            sanitize(entry.reason(), 1000),
            sanitize(entry.before(), 4000),
            sanitize(entry.after(), 4000),
            truncate(entry.outcome() == null ? "SUCCESS" : entry.outcome(), 30),
            source,
            DatabaseUtc.write(clock.instant()))
        .update();
  }

  /** Masks personal data that must not be copied into the log. */
  public static String sanitize(String value, int max) {
    if (value == null) return null;
    String masked =
        DIGITS
            .matcher(value.strip())
            .replaceAll(match -> "•••• " + match.group().substring(match.group().length() - 4));
    masked = EMAIL.matcher(masked).replaceAll("$1•••@$2");
    return truncate(masked, max);
  }

  private static String truncate(String value, int max) {
    if (value == null) return null;
    return value.length() <= max ? value : value.substring(0, max);
  }
}
