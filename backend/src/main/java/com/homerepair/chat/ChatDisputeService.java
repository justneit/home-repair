package com.homerepair.chat;

import com.homerepair.audit.AdminAudit;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.realtime.RealtimeIdentity;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.enums.Role;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class ChatDisputeService {
  private final ChatStore store;
  private final JdbcClient db;
  private final ChatService chat;
  private final RealtimeIdentity identity;
  private final NotificationService notifications;
  private final Clock clock;
  private final AdminAudit adminAudit;

  ChatDisputeService(
      ChatStore store,
      JdbcClient db,
      ChatService chat,
      RealtimeIdentity identity,
      NotificationService notifications,
      Clock clock,
      AdminAudit adminAudit) {
    this.adminAudit = adminAudit;
    this.store = store;
    this.db = db;
    this.chat = chat;
    this.identity = identity;
    this.notifications = notifications;
    this.clock = clock;
  }

  record Evidence(
      long conversationId,
      long bookingId,
      String title,
      String customerName,
      String workerName,
      ChatService.Page<ChatStore.Message> messages) {}

  record OpenDispute(long bookingId, String title, Instant openedAt) {}

  record Disputes(List<OpenDispute> items, Long next) {}

  @Transactional(readOnly = true)
  Disputes list(AuthenticatedUser admin, long before) {
    requireAdmin(admin);
    var items =
        db.sql(
                """
                SELECT b.id, r.title, b.closed_at FROM bookings b
                JOIN service_requests r ON r.id = b.service_request_id
                JOIN chat_conversations c ON c.quotation_id = b.quotation_id
                LEFT JOIN chat_dispute_resolutions d ON d.booking_id = b.id
                WHERE ((b.status = 'DISPUTED' AND d.booking_id IS NULL)
                  OR EXISTS (SELECT 1 FROM payment_disputes pd WHERE pd.booking_id = b.id AND pd.status = 'OPEN')
                  OR EXISTS (SELECT 1 FROM dispute_cases dc WHERE dc.booking_id = b.id
                    AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')))
                AND c.purged_at IS NULL
                AND (? = 0 OR b.id < ?) ORDER BY b.id DESC LIMIT 31
                """)
            .params(before, before)
            .query((rs, row) ->
                new OpenDispute(rs.getLong(1), rs.getString(2), DatabaseUtc.read(rs, "closed_at")))
            .list();
    var page = items.stream().limit(30).toList();
    return new Disputes(page, items.size() > 30 ? page.getLast().bookingId() : null);
  }

  Evidence history(AuthenticatedUser admin, long booking, long before) {
    var c = authorize(admin, booking);
    var messages = chat.historyPage(c.id(), before, null, c.quotationId());
    audit(admin.id(), c.id(), booking, "HISTORY");
    return new Evidence(c.id(), booking, c.title(), c.customerName(), c.workerName(), messages);
  }

  ChatService.ImageContent image(AuthenticatedUser admin, long booking, long message) {
    var c = authorize(admin, booking);
    var image = chat.image(c.id(), message, null, c.quotationId());
    audit(admin.id(), c.id(), booking, "IMAGE");
    return image;
  }

  void resolve(AuthenticatedUser admin, long booking, String note) {
    if (note == null || note.isBlank() || note.strip().length() > 500) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("note", "Nhập kết quả xử lý, tối đa 500 ký tự."));
    }
    var c = authorize(admin, booking);
    var now = clock.instant();
    db.sql(
            """
            INSERT INTO chat_dispute_resolutions (booking_id,admin_id,resolved_at,resolution) VALUES (?,?,?,?)
            """)
        .params(booking, admin.id(), DatabaseUtc.write(now), note.strip())
        .update();
    audit(admin.id(), c.id(), booking, "RESOLVE");
    for (long user : new long[] {c.customerId(), c.workerId()}) {
      notifications.notify(
          user,
          admin.id(),
          new Notice(
              "dispute-resolved:" + booking,
              "Tranh chấp dịch vụ đã được xử lý",
              ChatService.servicePath(c, user)),
          now);
    }
  }

  private ChatStore.Conversation authorize(AuthenticatedUser admin, long booking) {
    requireAdmin(admin);
    long id =
        db.sql(
                """
                SELECT c.id FROM chat_conversations c JOIN bookings b ON b.quotation_id = c.quotation_id
                WHERE b.id = ? AND (b.status = 'DISPUTED'
                  OR EXISTS (SELECT 1 FROM payment_disputes pd WHERE pd.booking_id = b.id AND pd.status = 'OPEN')
                  OR EXISTS (SELECT 1 FROM dispute_cases dc WHERE dc.booking_id = b.id
                    AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')))
                """)
            .param(booking)
            .query(Long.class)
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    store.lockRequest(store.internal(id).requestId());
    var c = store.internal(id);
    if (c.purgedAt() != null || !store.holds(c).contains(booking)) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
    return c;
  }

  private void requireAdmin(AuthenticatedUser admin) {
    identity.verify(admin);
    if (admin.role() != Role.ADMIN) throw new ApiException(ErrorCode.FORBIDDEN);
  }

  private void audit(long admin, long id, long booking, String operation) {
    db.sql(
            """
            INSERT INTO chat_dispute_access (conversation_id,admin_id,booking_id,operation,accessed_at)
            VALUES (?,?,?,?,?)
            """)
        .params(id, admin, booking, operation, DatabaseUtc.write(clock.instant()))
        .update();
    adminAudit.record(
        AdminAudit.Entry.of(
                admin,
                "DISPUTE_EVIDENCE_" + operation,
                AdminAudit.Category.EVIDENCE,
                "BOOKING",
                booking)
            .change(null, "conversation=" + id),
        "CHAT_DISPUTE_ACCESS");
  }
}
