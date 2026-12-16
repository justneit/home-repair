package com.homerepair.chat;

import com.homerepair.chat.ChatStore.Conversation;
import com.homerepair.chat.ChatStore.Message;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.realtime.RealtimeChanges;
import com.homerepair.realtime.RealtimeIdentity;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.PhotoSanitizer;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.user.enums.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ChatService {

  static final String STORAGE_AREA = "chat-images";
  private static final int PAGE_SIZE = 40;
  private static final int SEND_LIMIT = 25;

  private final ChatStore store;
  private final JdbcClient db;
  private final ChatRetention retention;
  private final Clock clock;
  private final RealtimeIdentity identity;
  private final UploadedFileValidator validator;
  private final FileStorageService storage;
  private final RealtimeChanges realtime;
  private final NotificationService notifications;

  ChatService(
      ChatStore store,
      JdbcClient db,
      ChatRetention retention,
      Clock clock,
      RealtimeIdentity identity,
      UploadedFileValidator validator,
      FileStorageService storage,
      RealtimeChanges realtime,
      NotificationService notifications) {
    this.store = store;
    this.db = db;
    this.retention = retention;
    this.clock = clock;
    this.identity = identity;
    this.validator = validator;
    this.storage = storage;
    this.realtime = realtime;
    this.notifications = notifications;
  }

  record ConversationView(
      long id,
      long requestId,
      long quotationId,
      Long bookingId,
      String bookingStatus,
      LocalDate appointmentDate,
      LocalTime appointmentTime,
      String title,
      String participantName,
      String state,
      String reason,
      Instant activityAt,
      Instant closesAt,
      Instant historyUntil,
      long unread,
      long peerReadId,
      String serviceDestination) {}

  record Page<T>(List<T> items, Long next) {}

  record History(ConversationView conversation, Page<Message> messages) {}

  record ImageContent(byte[] bytes, String contentType) {}

  record Counts(long unread) {}

  @Transactional(readOnly = true)
  public Page<ConversationView> list(AuthenticatedUser user, String q, long after) {
    participant(user);
    if (q.length() > 120) throw invalid("q", "Từ khóa dài tối đa 120 ký tự.");
    Instant now = clock.instant();
    var found = store.list(user.id(), q.strip(), now, after, PAGE_SIZE + 1);
    var page = found.stream().limit(PAGE_SIZE).map(c -> view(c, user, now)).toList();
    return new Page<>(page, found.size() > PAGE_SIZE ? page.getLast().id() : null);
  }

  @Transactional(readOnly = true)
  public List<ConversationView> forRequest(AuthenticatedUser user, long request) {
    participant(user);
    var now = clock.instant();
    return store.forRequest(user.id(), request, now).stream().map(c -> view(c, user, now)).toList();
  }

  @Transactional(readOnly = true)
  public Counts count(AuthenticatedUser user) {
    participant(user);
    return new Counts(store.unread(user.id(), clock.instant()));
  }

  @Transactional(readOnly = true)
  public History history(AuthenticatedUser user, long id, long before) {
    participant(user);
    Instant now = clock.instant();
    return new History(
        view(visible(user.id(), id, now), user, now),
        historyPage(id, before, now.minus(retention.history()), null));
  }

  @Transactional(readOnly = true)
  public ImageContent image(AuthenticatedUser user, long id, long messageId) {
    participant(user);
    Instant now = clock.instant();
    visible(user.id(), id, now);
    return image(id, messageId, now.minus(retention.history()), null);
  }

  @Transactional(timeout = 30, isolation = Isolation.READ_COMMITTED)
  public Message send(
      AuthenticatedUser user,
      long id,
      long quotationId,
      UUID clientId,
      String body,
      MultipartFile image) {
    participant(user);
    lockOwn(user.id(), id);
    Instant now = clock.instant();
    Conversation c = visible(user.id(), id, now);
    if (c.quotationId() != quotationId) throw new ApiException(ErrorCode.CHAT_CLOSED);
    String key = clientId.toString();
    var previous =
        db.sql(
                """
                SELECT * FROM chat_messages WHERE conversation_id = ? AND sender_id = ? AND client_id = ? AND quotation_id = ?
                """)
            .params(id, user.id(), key, c.quotationId())
            .query(ChatStore::message)
            .optional();
    if (previous.isPresent()) return previous.get();
    if (c.closedAt() != null && !now.isBefore(c.closedAt())) {
      throw new ApiException(ErrorCode.CHAT_CLOSED);
    }
    String text = body == null || body.isBlank() ? null : body.strip();
    if (text != null
        && (text.length() > 2000
            || text.chars()
                .anyMatch(
                    ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t'))) {
      throw invalid("body", "Tin nhắn không hợp lệ hoặc vượt quá 2.000 ký tự.");
    }
    if (text == null && image == null)
      throw invalid("body", "Vui lòng nhập tin nhắn hoặc chọn ảnh.");
    limit(user.id(), now);
    String storageKey = null;
    String contentType = null;
    if (image != null) {
      Map<String, String> errors = new HashMap<>();
      var file =
          validator.validate(image, UploadedFileValidator.IMAGES, "image", errors, 5 * 1024 * 1024);
      if (file == null)
        throw invalid("image", "Ảnh phải là JPEG, PNG hoặc WebP hợp lệ, tối đa 5 MB.");
      file = PhotoSanitizer.withoutMetadata(file.content(), file.kind(), 1800, "image");
      storageKey = storage.store(STORAGE_AREA, file);
      contentType = file.kind().contentType();
    }
    db.sql(
            """
            INSERT INTO chat_messages (conversation_id,sender_id,quotation_id,client_id,body,storage_key,content_type,created_at)
            VALUES (:id,:sender,:quotation,:client,:body,:key,:type,:at)
            """)
        .param("id", id)
        .param("sender", user.id())
        .param("quotation", c.quotationId())
        .param("client", key)
        .param("body", text)
        .param("key", storageKey)
        .param("type", contentType)
        .param("at", DatabaseUtc.write(now))
        .update();
    Message sent =
        db.sql(
                """
                SELECT * FROM chat_messages WHERE conversation_id = ? AND sender_id = ? AND client_id = ? AND quotation_id = ?
                """)
            .params(id, user.id(), key, c.quotationId())
            .query(ChatStore::message)
            .single();
    db.sql("UPDATE chat_conversations SET activity_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), id)
        .update();
    long peer = c.peer(user.id());
    String recipientRoot = peer == c.customerId() ? "/customer" : "/worker";
    notifications.notify(
        peer,
        user.id(),
        new Notice(
            "message:" + sent.id(),
            "Bạn có tin nhắn mới",
            recipientRoot + "/messages?conversation=" + id,
            servicePath(c, peer),
            id),
        now);
    realtime.chat(c.customerId(), c.workerId());
    return sent;
  }

  public void read(AuthenticatedUser user, long id, long through) {
    participant(user);
    lockOwn(user.id(), id);
    Conversation c = visible(user.id(), id, clock.instant());
    long cursor =
        db.sql(
                """
                SELECT COALESCE(MAX(id),0) FROM chat_messages WHERE conversation_id = ? AND id <= ?
                """)
            .params(id, through)
            .query(Long.class)
            .single();
    String field = c.customerId() == user.id() ? "customer_read_id" : "worker_read_id";
    int updated =
        db.sql("UPDATE chat_conversations SET " + field + " = ? WHERE id = ? AND " + field + " < ?")
            .params(cursor, id, cursor)
            .update();
    if (updated != 0) realtime.chat(c.customerId(), c.workerId());
  }

  @Transactional(readOnly = true)
  public boolean canView(long userId, long id) {
    try {
      visible(userId, id, clock.instant());
      return true;
    } catch (ApiException e) {
      if (e.getErrorCode() != ErrorCode.NOT_FOUND) throw e;
      return false;
    }
  }

  Page<Message> historyPage(long id, long before, Instant cutoff, Long quotation) {
    var found = store.history(id, before, PAGE_SIZE + 1, cutoff, quotation);
    var items = found.stream().limit(PAGE_SIZE).toList();
    return new Page<>(items, found.size() > PAGE_SIZE ? items.getLast().id() : null);
  }

  ImageContent image(long id, long messageId, Instant cutoff, Long quotation) {
    var image = store.image(id, messageId, cutoff, quotation);
    return new ImageContent(storage.read(image.key()), image.contentType());
  }

  private void lockOwn(long user, long id) {
    store.lockRequest(store.find(id, user, clock.instant().minus(retention.history())).requestId());
  }

  private Conversation visible(long user, long id, Instant now) {
    Conversation c = store.find(id, user, now.minus(retention.history()));
    if (c.purgedAt() != null
        || c.closedAt() != null && !now.isBefore(c.closedAt().plus(retention.history()))) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
    return c;
  }

  private void participant(AuthenticatedUser user) {
    identity.verify(user);
    if (user.role() == Role.ADMIN) throw new ApiException(ErrorCode.FORBIDDEN);
  }

  private void limit(long user, Instant now) {
    // A per-sender row serializes the rolling limit even across different requests.
    db.sql(
            """
            INSERT INTO chat_send_limits (user_id) VALUES (?) ON DUPLICATE KEY UPDATE user_id = user_id
            """)
        .param(user)
        .update();
    long count =
        db.sql("SELECT COUNT(*) FROM chat_messages WHERE sender_id = ? AND created_at >= ?")
            .params(user, DatabaseUtc.write(now.minusSeconds(60)))
            .query(Long.class)
            .single();
    if (count >= SEND_LIMIT) throw new ApiException(ErrorCode.CHAT_RATE_LIMITED);
  }

  private ConversationView view(Conversation c, AuthenticatedUser user, Instant now) {
    boolean customer = c.customerId() == user.id();
    String state =
        c.closedAt() == null ? "ACTIVE" : now.isBefore(c.closedAt()) ? "GRACE" : "READ_ONLY";
    return new ConversationView(
        c.id(),
        c.requestId(),
        c.quotationId(),
        c.bookingId(),
        c.bookingStatus(),
        c.appointmentDate(),
        c.appointmentTime(),
        c.title(),
        customer ? c.workerName() : c.customerName(),
        state,
        c.reason(),
        c.activityAt(),
        c.closedAt(),
        c.closedAt() == null ? null : c.closedAt().plus(retention.history()),
        c.unread(),
        customer ? c.workerReadId() : c.customerReadId(),
        servicePath(c, user.id()));
  }

  static String servicePath(Conversation c, long userId) {
    if (userId == c.customerId()) return "/customer/requests/" + c.requestId();
    if (c.bookingId() != null) return "/worker/bookings/" + c.bookingId();
    return "/worker/quotations/" + c.quotationId();
  }

  private static ApiException invalid(String field, String message) {
    return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, message));
  }
}
