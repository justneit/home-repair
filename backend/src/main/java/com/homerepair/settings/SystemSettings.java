package com.homerepair.settings;

import com.homerepair.audit.AdminAudit;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrator-managed operational settings with validated ranges and a change history. A setting
 * without a stored value uses its configured default (environment variable or the established
 * constant), so existing installations keep their behavior until an administrator changes it.
 *
 * <p>Financial policy values (commission, debt limit, deposits, withdrawals, settlement) are not
 * stored here: they stay versioned in {@code finance_policies} and are changed through the finance
 * policy service, which snapshots them per booking.
 *
 * <p>Retention-sensitive settings are applied <em>leniently</em> after a decrease: until the
 * previous period has fully elapsed since the change, the longer previous value still applies. A
 * shorter chat purge period therefore never deletes history earlier than promised when it was
 * closed, and a shorter review window does not take away a window that was already open.
 */
@Service
public class SystemSettings {

  /** Unit of a setting value (whole numbers). */
  public enum Unit {
    HOURS,
    DAYS,
    COUNT
  }

  public enum Key {
    REVIEW_SUBMISSION_DAYS("REVIEW", Unit.DAYS, 1, 365, true),
    REVIEW_EDIT_DAYS("REVIEW", Unit.DAYS, 0, 90, true),
    CHAT_COMPLETION_GRACE_HOURS("CHAT", Unit.HOURS, 0, 168, false),
    CHAT_HISTORY_DAYS("CHAT", Unit.DAYS, 1, 365, false),
    CHAT_PURGE_DAYS("CHAT", Unit.DAYS, 7, 1825, true),
    CHAT_SEND_LIMIT_PER_MINUTE("CHAT", Unit.COUNT, 5, 200, false),
    DISPUTE_FILING_DAYS("DISPUTE", Unit.DAYS, 1, 365, true),
    DISPUTE_EVIDENCE_DAYS("DISPUTE", Unit.DAYS, 1, 30, false);

    private final String group;
    private final Unit unit;
    private final long min;
    private final long max;
    private final boolean lenientOnDecrease;

    Key(String group, Unit unit, long min, long max, boolean lenientOnDecrease) {
      this.group = group;
      this.unit = unit;
      this.min = min;
      this.max = max;
      this.lenientOnDecrease = lenientOnDecrease;
    }

    public String group() {
      return group;
    }

    public Unit unit() {
      return unit;
    }

    Duration duration(long value) {
      return switch (unit) {
        case HOURS -> Duration.ofHours(value);
        case DAYS -> Duration.ofDays(value);
        case COUNT -> throw new IllegalStateException(name() + " is not a period");
      };
    }
  }

  /** Current value of one setting for the administration screen. */
  public record SettingView(
      String key,
      String group,
      String unit,
      long value,
      long defaultValue,
      long min,
      long max,
      boolean overridden,
      int version,
      boolean lenientOnDecrease,
      String updatedBy,
      Instant updatedAt) {}

  public record Change(Long value, Integer expectedVersion, String reason) {}

  public record ChangeRow(
      long id,
      String key,
      String previousValue,
      String newValue,
      String reason,
      String adminName,
      Instant effectiveAt) {}

  private record Stored(long value, int version, String updatedBy, Instant updatedAt) {}

  private static final Duration CACHE_TTL = Duration.ofSeconds(30);

  private final JdbcClient db;
  private final AdminAudit audit;
  private final Clock clock;
  private final Map<Key, Long> defaults = new EnumMap<>(Key.class);
  private final Map<Key, Duration> configuredDurations = new EnumMap<>(Key.class);
  private final Map<Key, Cached> cache = new ConcurrentHashMap<>();

  private record Cached(Duration value, Instant loadedAt) {}

  public SystemSettings(
      JdbcClient db,
      AdminAudit audit,
      Clock clock,
      @Value("${app.chat.completion-grace}") Duration chatGrace,
      @Value("${app.chat.history-retention}") Duration chatHistory,
      @Value("${app.chat.purge-retention}") Duration chatPurge) {
    this.db = db;
    this.audit = audit;
    this.clock = clock;
    if (chatGrace.isNegative()
        || chatHistory.isNegative()
        || chatPurge.compareTo(chatHistory) < 0) {
      throw new IllegalArgumentException("Invalid chat retention periods");
    }
    defaults.put(Key.REVIEW_SUBMISSION_DAYS, 30L);
    defaults.put(Key.REVIEW_EDIT_DAYS, 7L);
    defaults.put(Key.CHAT_COMPLETION_GRACE_HOURS, ceil(chatGrace, Duration.ofHours(1)));
    defaults.put(Key.CHAT_HISTORY_DAYS, ceil(chatHistory, Duration.ofDays(1)));
    defaults.put(Key.CHAT_PURGE_DAYS, ceil(chatPurge, Duration.ofDays(1)));
    defaults.put(Key.CHAT_SEND_LIMIT_PER_MINUTE, 25L);
    defaults.put(Key.DISPUTE_FILING_DAYS, 30L);
    defaults.put(Key.DISPUTE_EVIDENCE_DAYS, 3L);
    // Exact configured periods are used while no administrator value exists.
    configuredDurations.put(Key.CHAT_COMPLETION_GRACE_HOURS, chatGrace);
    configuredDurations.put(Key.CHAT_HISTORY_DAYS, chatHistory);
    configuredDurations.put(Key.CHAT_PURGE_DAYS, chatPurge);
  }

  // --- reads used by other modules ---------------------------------------------------------------

  /** The period in force now. */
  public Duration duration(Key key) {
    var cached = cache.get(key);
    Instant now = clock.instant();
    if (cached != null && cached.loadedAt().plus(CACHE_TTL).isAfter(now)) return cached.value();
    Duration value =
        stored(key)
            .map(s -> key.duration(s.value()))
            .orElseGet(
                () -> configuredDurations.getOrDefault(key, key.duration(defaults.get(key))));
    cache.put(key, new Cached(value, now));
    return value;
  }

  /**
   * The period to apply to existing records: the current value, or a longer previous value while
   * that previous period has not elapsed since it was replaced.
   */
  public Duration lenientDuration(Key key) {
    Duration current = duration(key);
    if (!key.lenientOnDecrease) return current;
    Instant now = clock.instant();
    Duration result = current;
    var changes =
        db.sql(
                """
                SELECT previous_value, effective_at FROM system_setting_changes
                WHERE setting_key = ? ORDER BY effective_at DESC, id DESC LIMIT 20
                """)
            .param(key.name())
            .query((rs, n) ->
                new Object[] {
                  Long.parseLong(rs.getString(1)), DatabaseUtc.read(rs, "effective_at")
                })
            .list();
    for (var change : changes) {
      Duration previous = key.duration((Long) change[0]);
      Instant replacedAt = (Instant) change[1];
      if (previous.compareTo(result) > 0 && replacedAt.plus(previous).isAfter(now)) {
        result = previous;
      }
    }
    return result;
  }

  public long count(Key key) {
    if (key.unit != Unit.COUNT) throw new IllegalArgumentException(key + " is not a count");
    return stored(key).map(Stored::value).orElse(defaults.get(key));
  }

  // --- administration
  // ------------------------------------------------------------------------------

  /** Forgets cached values (after changes made directly in the database, e.g. in tests). */
  public void clearCache() {
    cache.clear();
  }

  @Transactional(readOnly = true)
  public List<SettingView> list() {
    List<SettingView> views = new ArrayList<>();
    for (Key key : Key.values()) {
      long fallback = defaults.get(key);
      var stored = stored(key);
      views.add(
          new SettingView(
              key.name(),
              key.group,
              key.unit.name(),
              stored.map(Stored::value).orElse(fallback),
              fallback,
              key.min,
              key.max,
              stored.isPresent(),
              stored.map(Stored::version).orElse(0),
              key.lenientOnDecrease,
              stored.map(Stored::updatedBy).orElse(null),
              stored.map(Stored::updatedAt).orElse(null)));
    }
    return views;
  }

  /**
   * Changes one setting. {@code expectedVersion} is the version the administrator saw; a concurrent
   * change makes the update fail with a conflict instead of silently overwriting it.
   */
  @Transactional
  public SettingView change(long adminId, String rawKey, Change change) {
    Key key = parse(rawKey);
    var errors = new java.util.LinkedHashMap<String, String>();
    if (change.value() == null || change.value() < key.min || change.value() > key.max) {
      errors.put("value", "Giá trị từ %d đến %d.".formatted(key.min, key.max));
    }
    if (change.reason() == null
        || change.reason().strip().length() < 10
        || change.reason().strip().length() > 500) {
      errors.put("reason", "Nhập lý do thay đổi (10–500 ký tự).");
    }
    if (change.expectedVersion() == null || change.expectedVersion() < 0) {
      errors.put("expectedVersion", "Thiếu phiên bản hiện tại.");
    }
    if (errors.isEmpty()) crossCheck(key, change.value(), errors);
    if (!errors.isEmpty()) throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.copyOf(errors));

    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var current =
        db.sql(
                "SELECT setting_value, version FROM system_settings WHERE setting_key = ? FOR UPDATE")
            .param(key.name())
            .query((rs, n) -> new long[] {Long.parseLong(rs.getString(1)), rs.getInt(2)})
            .optional();
    int version = current.map(c -> (int) c[1]).orElse(0);
    if (version != change.expectedVersion()) throw new ApiException(ErrorCode.SETTINGS_CONFLICT);
    long previous = current.map(c -> c[0]).orElse(defaults.get(key));
    if (previous == change.value()) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("value", "Giá trị mới trùng giá trị hiện tại."));
    }
    try {
      if (current.isEmpty()) {
        db.sql(
                """
                INSERT INTO system_settings (setting_key, setting_value, version, updated_by_id, updated_at)
                VALUES (?,?,1,?,?)
                """)
            .params(key.name(), Long.toString(change.value()), adminId, DatabaseUtc.write(now))
            .update();
      } else {
        db.sql(
                """
                UPDATE system_settings SET setting_value = ?, version = version + 1,
                  updated_by_id = ?, updated_at = ? WHERE setting_key = ? AND version = ?
                """)
            .params(
                Long.toString(change.value()), adminId, DatabaseUtc.write(now), key.name(), version)
            .update();
      }
    } catch (DuplicateKeyException ex) {
      throw new ApiException(ErrorCode.SETTINGS_CONFLICT);
    }
    db.sql(
            """
            INSERT INTO system_setting_changes
              (setting_key, previous_value, new_value, reason, admin_id, effective_at, created_at)
            VALUES (?,?,?,?,?,?,?)
            """)
        .params(
            key.name(),
            Long.toString(previous),
            Long.toString(change.value()),
            change.reason().strip(),
            adminId,
            DatabaseUtc.write(now),
            DatabaseUtc.write(now))
        .update();
    audit.record(
        AdminAudit.Entry.of(adminId, "SETTING_CHANGED", AdminAudit.Category.POLICY, "SETTING", null)
            .reason(change.reason())
            .change(key.name() + "=" + previous, key.name() + "=" + change.value()));
    cache.remove(key);
    if (org.springframework.transaction.support.TransactionSynchronizationManager
        .isSynchronizationActive()) {
      org.springframework.transaction.support.TransactionSynchronizationManager
          .registerSynchronization(
              new org.springframework.transaction.support.TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                  cache.remove(key);
                }
              });
    }
    return list().stream().filter(v -> v.key().equals(key.name())).findFirst().orElseThrow();
  }

  @Transactional(readOnly = true)
  public List<ChangeRow> history(String key) {
    String filter = key == null || key.isBlank() ? null : parse(key).name();
    return db.sql(
            """
            SELECT c.*, u.full_name FROM system_setting_changes c JOIN users u ON u.id = c.admin_id
            WHERE (? IS NULL OR c.setting_key = ?) ORDER BY c.effective_at DESC, c.id DESC LIMIT 100
            """)
        .params(filter, filter)
        .query((rs, n) ->
            new ChangeRow(
                rs.getLong("id"),
                rs.getString("setting_key"),
                rs.getString("previous_value"),
                rs.getString("new_value"),
                rs.getString("reason"),
                rs.getString("full_name"),
                DatabaseUtc.read(rs, "effective_at")))
        .list();
  }

  /** Rules between settings: chat content is never purged before the history period ends. */
  private void crossCheck(Key key, long value, Map<String, String> errors) {
    if (key == Key.CHAT_HISTORY_DAYS && value > valueOf(Key.CHAT_PURGE_DAYS)) {
      errors.put("value", "Thời hạn xem không được dài hơn thời hạn xóa vĩnh viễn.");
    }
    if (key == Key.CHAT_PURGE_DAYS && value < valueOf(Key.CHAT_HISTORY_DAYS)) {
      errors.put("value", "Thời hạn xóa vĩnh viễn không được ngắn hơn thời hạn xem.");
    }
  }

  private long valueOf(Key key) {
    return stored(key).map(Stored::value).orElse(defaults.get(key));
  }

  private java.util.Optional<Stored> stored(Key key) {
    return db.sql(
            """
            SELECT s.setting_value, s.version, u.full_name, s.updated_at FROM system_settings s
            LEFT JOIN users u ON u.id = s.updated_by_id WHERE s.setting_key = ?
            """)
        .param(key.name())
        .query((rs, n) ->
            new Stored(
                Long.parseLong(rs.getString(1)),
                rs.getInt(2),
                rs.getString(3),
                DatabaseUtc.read(rs, "updated_at")))
        .optional();
  }

  private static Key parse(String key) {
    try {
      return Key.valueOf(key);
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
  }

  private static long ceil(Duration value, Duration unit) {
    long units = value.toNanos() / unit.toNanos();
    return value.toNanos() % unit.toNanos() == 0 ? units : units + 1;
  }
}
