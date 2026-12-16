package com.homerepair.notification;

import com.homerepair.chat.ChatService;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.realtime.RealtimeChanges;
import com.homerepair.realtime.RealtimeIdentity;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Thông báo")
class NotificationController {
  private static final int SIZE = 30;
  private final JdbcClient db;
  private final RealtimeIdentity identity;
  private final RealtimeChanges realtime;
  private final ChatService chat;
  private final Clock clock;

  NotificationController(
      JdbcClient db,
      RealtimeIdentity identity,
      RealtimeChanges realtime,
      ChatService chat,
      Clock clock) {
    this.db = db;
    this.identity = identity;
    this.realtime = realtime;
    this.chat = chat;
    this.clock = clock;
  }

  enum Filter {
    ALL,
    READ,
    UNREAD
  }

  record Notification(
      long id,
      String title,
      String destination,
      String fallbackDestination,
      Long conversationId,
      Instant createdAt,
      Instant readAt) {}

  record Page(List<Notification> items, Long next) {}

  record Counts(long unread) {}

  @GetMapping
  Page list(
      @AuthenticationPrincipal AuthenticatedUser user,
      @RequestParam(defaultValue = "ALL") Filter filter,
      @RequestParam(defaultValue = "0") long before) {
    identity.verify(user);
    String condition =
        switch (filter) {
          case READ -> "AND read_at IS NOT NULL ";
          case UNREAD -> "AND read_at IS NULL ";
          case ALL -> "";
        };
    var rows =
        db.sql(
                """
                SELECT id,title,destination,fallback_destination,conversation_id,created_at,read_at
                FROM in_app_notifications WHERE recipient_id = ? AND (? = 0 OR id < ?)
                """
                    + condition
                    + "ORDER BY id DESC LIMIT ?")
            .params(user.id(), before, before, SIZE + 1)
            .query((rs, row) ->
                new Notification(
                    rs.getLong("id"),
                    rs.getString("title"),
                    rs.getString("destination"),
                    rs.getString("fallback_destination"),
                    rs.getObject("conversation_id", Long.class),
                    DatabaseUtc.read(rs, "created_at"),
                    DatabaseUtc.read(rs, "read_at")))
            .list();
    var items = rows.stream().limit(SIZE).map(item -> destination(user.id(), item)).toList();
    return new Page(items, rows.size() > SIZE ? items.getLast().id() : null);
  }

  @GetMapping("/unread")
  Counts count(@AuthenticationPrincipal AuthenticatedUser user) {
    identity.verify(user);
    return new Counts(
        db.sql(
                "SELECT COUNT(*) FROM in_app_notifications WHERE recipient_id = ? AND read_at IS NULL")
            .param(user.id())
            .query(Long.class)
            .single());
  }

  @PutMapping("/{id}/read")
  @Transactional
  ResponseEntity<Void> read(
      @AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
    identity.verify(user);
    mark(user.id(), id);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/read")
  @Transactional
  ResponseEntity<Void> readAll(@AuthenticationPrincipal AuthenticatedUser user) {
    identity.verify(user);
    mark(user.id(), null);
    return ResponseEntity.noContent().build();
  }

  private void mark(long user, Long id) {
    int updated =
        db.sql(
                """
                UPDATE in_app_notifications SET read_at = :now
                WHERE recipient_id = :user AND read_at IS NULL AND (:id IS NULL OR id = :id)
                """)
            .param("now", DatabaseUtc.write(clock.instant()))
            .param("user", user)
            .param("id", id)
            .update();
    if (updated > 0) realtime.notifications(user);
  }

  private Notification destination(long user, Notification item) {
    if (item.conversationId() == null || chat.canView(user, item.conversationId())) return item;
    return new Notification(
        item.id(),
        item.title(),
        item.fallbackDestination(),
        null,
        null,
        item.createdAt(),
        item.readAt());
  }
}
