package com.homerepair.chat;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ChatStore {
  private static final String CATALOG =
      """
      WITH chat AS (
        SELECT c.*, q.id round_id, r.title, customer.full_name customer_name, worker.full_name worker_name,
               b.id booking_id, b.status booking_status, b.appointment_date, b.appointment_time,
               CASE
                 WHEN b.status = 'COMPLETED' THEN 'COMPLETED'
                 WHEN b.status IN ('CANCELLED','TERMINATED','DISPUTED') THEN b.status
                 WHEN q.status = 'WITHDRAWN' THEN 'WITHDRAWN'
                 WHEN q.status IN ('CLOSED','REJECTED') THEN COALESCE(q.closed_reason, 'REJECTED')
                 WHEN r.status IN ('CANCELLED','TERMINATED','DISPUTED','WORKER_CANCELLED') THEN r.status
               END reason,
               CASE
                 WHEN b.status = 'COMPLETED' THEN TIMESTAMPADD(MICROSECOND, :grace,
                     COALESCE(b.closed_at, b.updated_at))
                 WHEN b.status IN ('CANCELLED','TERMINATED','DISPUTED') THEN COALESCE(b.closed_at,b.updated_at)
                 WHEN q.status IN ('WITHDRAWN','CLOSED','REJECTED') THEN COALESCE(q.closed_at,q.updated_at)
                 WHEN r.status IN ('CANCELLED','TERMINATED','DISPUTED','WORKER_CANCELLED')
                     THEN COALESCE(r.cancelled_at,r.updated_at)
               END closed_at
          FROM chat_conversations c
          JOIN worker_profiles p ON p.user_id = c.worker_id
          JOIN quotations q ON q.service_request_id = c.service_request_id AND q.worker_profile_id = p.id
          JOIN service_requests r ON r.id = c.service_request_id
          JOIN users customer ON customer.id = c.customer_id
          JOIN users worker ON worker.id = c.worker_id
          LEFT JOIN bookings b ON b.quotation_id = q.id
      )
      """;

  private static final String VISIBLE =
      "quotation_id = round_id AND purged_at IS NULL AND (closed_at IS NULL OR closed_at > :historyCutoff)";
  private static final String MEMBER = "(customer_id = :user OR worker_id = :user)";
  private static final String UNREAD =
      """
      FROM chat_messages m JOIN chat rounds ON rounds.round_id = m.quotation_id
      WHERE m.conversation_id = chat.id AND m.sender_id <> :user
      AND (rounds.closed_at IS NULL OR rounds.closed_at > :historyCutoff)
      AND m.id > CASE WHEN customer_id = :user THEN customer_read_id ELSE worker_read_id END
      """;

  private final JdbcClient db;
  private final ChatRetention retention;

  ChatStore(JdbcClient db, ChatRetention retention) {
    this.db = db;
    this.retention = retention;
  }

  record Conversation(
      long id,
      long requestId,
      long quotationId,
      Long bookingId,
      String bookingStatus,
      LocalDate appointmentDate,
      LocalTime appointmentTime,
      long customerId,
      long workerId,
      String customerName,
      String workerName,
      String title,
      Instant activityAt,
      Instant closedAt,
      Instant purgedAt,
      String reason,
      long customerReadId,
      long workerReadId,
      long unread) {
    long peer(long userId) {
      return userId == customerId ? workerId : customerId;
    }
  }

  record Message(long id, long senderId, String body, boolean image, Instant createdAt) {}

  record Image(String key, String contentType) {}

  private JdbcClient.StatementSpec catalog(String sql) {
    return db.sql(CATALOG + sql).param("grace", retention.grace().toNanos() / 1000);
  }

  List<Conversation> list(long user, String search, Instant now, long after, int limit) {
    String pattern = "%" + search.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    return catalog(
            """
            SELECT chat.*, (SELECT COUNT(*) %s) unread FROM chat
            WHERE %s AND %s
              AND (:after = 0 OR (activity_at, id) <
                   (SELECT activity_at, id FROM chat WHERE id = :after AND quotation_id = round_id AND %s))
              AND (title LIKE :pattern ESCAPE '!' OR
                   CASE WHEN customer_id = :user THEN worker_name ELSE customer_name END LIKE :pattern ESCAPE '!')
            ORDER BY activity_at DESC, id DESC LIMIT :limit
            """
                .formatted(UNREAD, MEMBER, VISIBLE, MEMBER))
        .param("user", user)
        .param("pattern", pattern)
        .param("after", after)
        .param("historyCutoff", DatabaseUtc.write(now.minus(retention.history())))
        .param("limit", limit)
        .query(ChatStore::conversation)
        .list();
  }

  List<Conversation> forRequest(long user, long request, Instant now) {
    return catalog(
            "SELECT chat.*, (SELECT COUNT(*) "
                + UNREAD
                + ") unread FROM chat WHERE "
                + MEMBER
                + " AND "
                + VISIBLE
                + " AND service_request_id = :request ORDER BY id")
        .param("user", user)
        .param("request", request)
        .param("historyCutoff", DatabaseUtc.write(now.minus(retention.history())))
        .query(ChatStore::conversation)
        .list();
  }

  long unread(long user, Instant now) {
    return catalog(
            "SELECT COALESCE(SUM((SELECT COUNT(*) "
                + UNREAD
                + ")),0) FROM chat WHERE "
                + MEMBER
                + " AND "
                + VISIBLE)
        .param("user", user)
        .param("historyCutoff", DatabaseUtc.write(now.minus(retention.history())))
        .query(Long.class)
        .single();
  }

  Conversation find(long id, long user, Instant cutoff) {
    return catalog(
            "SELECT chat.*, (SELECT COUNT(*) "
                + UNREAD
                + ") unread FROM chat WHERE id = :id AND quotation_id = round_id AND "
                + MEMBER)
        .param("id", id)
        .param("user", user)
        .param("historyCutoff", DatabaseUtc.write(cutoff))
        .query(ChatStore::conversation)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  Conversation internal(long id) {
    return catalog("SELECT chat.*, 0 unread FROM chat WHERE id = :id AND quotation_id = round_id")
        .param("id", id)
        .query(ChatStore::conversation)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  void lockRequest(long requestId) {
    db.sql("SELECT id FROM service_requests WHERE id = ? FOR UPDATE")
        .param(requestId)
        .query(Long.class)
        .single();
  }

  record DueRound(long conversationId, long quotationId, long requestId) {}

  List<DueRound> due(Instant cutoff, long after) {
    return catalog(
            """
            SELECT id, round_id, service_request_id FROM chat WHERE closed_at <= :cutoff AND round_id > :after
              AND ((round_id = quotation_id AND purged_at IS NULL)
                OR EXISTS (SELECT 1 FROM chat_messages m WHERE m.quotation_id = chat.round_id))
              AND NOT EXISTS (SELECT 1 FROM bookings b LEFT JOIN chat_dispute_resolutions d
                ON d.booking_id = b.id WHERE b.id = chat.booking_id
                AND ((b.status = 'DISPUTED' AND d.booking_id IS NULL)
                  OR EXISTS (SELECT 1 FROM payment_disputes pd WHERE pd.booking_id = b.id AND pd.status = 'OPEN')
                  OR EXISTS (SELECT 1 FROM dispute_cases dc WHERE dc.booking_id = b.id
                    AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE'))))
            ORDER BY round_id LIMIT 200
            """)
        .param("cutoff", DatabaseUtc.write(cutoff))
        .param("after", after)
        .query((rs, row) -> new DueRound(rs.getLong(1), rs.getLong(2), rs.getLong(3)))
        .list();
  }

  boolean isDue(DueRound round, Instant cutoff) {
    return catalog(
                """
                SELECT COUNT(*) FROM chat WHERE round_id = :quote AND closed_at <= :cutoff
                AND NOT EXISTS (SELECT 1 FROM bookings b LEFT JOIN chat_dispute_resolutions d
                  ON d.booking_id = b.id WHERE b.id = chat.booking_id
                  AND ((b.status = 'DISPUTED' AND d.booking_id IS NULL)
                    OR EXISTS (SELECT 1 FROM payment_disputes pd WHERE pd.booking_id = b.id AND pd.status = 'OPEN')
                  OR EXISTS (SELECT 1 FROM dispute_cases dc WHERE dc.booking_id = b.id
                    AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE'))))
                """)
            .param("quote", round.quotationId())
            .param("cutoff", DatabaseUtc.write(cutoff))
            .query(Long.class)
            .single()
        != 0;
  }

  List<Long> holds(Conversation c) {
    return db.sql(
            """
            SELECT b.id FROM bookings b JOIN worker_profiles w ON w.id = b.worker_profile_id
            LEFT JOIN chat_dispute_resolutions d ON d.booking_id = b.id
            WHERE b.service_request_id = ? AND w.user_id = ?
            AND ((b.status = 'DISPUTED' AND d.booking_id IS NULL)
              OR EXISTS (SELECT 1 FROM payment_disputes pd WHERE pd.booking_id = b.id AND pd.status = 'OPEN')
                  OR EXISTS (SELECT 1 FROM dispute_cases dc WHERE dc.booking_id = b.id
                    AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')))
            ORDER BY b.id
            """)
        .params(c.requestId(), c.workerId())
        .query(Long.class)
        .list();
  }

  List<Message> history(long id, long before, int limit, Instant cutoff, Long quotation) {
    return catalog(
            """
            SELECT m.* FROM chat_messages m JOIN chat ON chat.round_id = m.quotation_id
            WHERE m.conversation_id = :id AND (:before = 0 OR m.id < :before)
            AND (:cutoff IS NULL OR chat.closed_at IS NULL OR chat.closed_at > :cutoff)
                AND (:quotation IS NULL OR m.quotation_id = :quotation)
            ORDER BY m.id DESC LIMIT :limit
            """)
        .param("id", id)
        .param("before", before)
        .param("limit", limit)
        .param("cutoff", cutoff == null ? null : DatabaseUtc.write(cutoff))
        .param("quotation", quotation)
        .query(ChatStore::message)
        .list();
  }

  Image image(long id, long messageId, Instant cutoff, Long quotation) {
    return catalog(
            """
            SELECT m.storage_key, m.content_type FROM chat_messages m
            JOIN chat ON chat.round_id = m.quotation_id
            WHERE m.conversation_id = :id AND m.id = :message AND m.storage_key IS NOT NULL
            AND (:cutoff IS NULL OR chat.closed_at IS NULL OR chat.closed_at > :cutoff)
                AND (:quotation IS NULL OR m.quotation_id = :quotation)
            """)
        .param("id", id)
        .param("message", messageId)
        .param("cutoff", cutoff == null ? null : DatabaseUtc.write(cutoff))
        .param("quotation", quotation)
        .query((rs, row) -> new Image(rs.getString(1), rs.getString(2)))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  static Message message(ResultSet rs, int row) throws SQLException {
    return new Message(
        rs.getLong("id"),
        rs.getLong("sender_id"),
        rs.getString("body"),
        rs.getString("storage_key") != null,
        DatabaseUtc.read(rs, "created_at"));
  }

  private static Conversation conversation(ResultSet rs, int row) throws SQLException {
    return new Conversation(
        rs.getLong("id"),
        rs.getLong("service_request_id"),
        rs.getLong("quotation_id"),
        rs.getObject("booking_id", Long.class),
        rs.getString("booking_status"),
        rs.getObject("appointment_date", LocalDate.class),
        rs.getObject("appointment_time", LocalTime.class),
        rs.getLong("customer_id"),
        rs.getLong("worker_id"),
        rs.getString("customer_name"),
        rs.getString("worker_name"),
        rs.getString("title"),
        DatabaseUtc.read(rs, "activity_at"),
        DatabaseUtc.read(rs, "closed_at"),
        DatabaseUtc.read(rs, "purged_at"),
        rs.getString("reason"),
        rs.getLong("customer_read_id"),
        rs.getLong("worker_read_id"),
        rs.getLong("unread"));
  }
}
