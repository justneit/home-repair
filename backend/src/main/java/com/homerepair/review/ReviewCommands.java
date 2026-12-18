package com.homerepair.review;

import static com.homerepair.common.persistence.DatabaseUtc.*;

import com.homerepair.audit.AdminAudit;
import com.homerepair.common.exception.*;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.storage.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
@RequiredArgsConstructor
class ReviewCommands {
  private final JdbcClient db;
  private final ReviewPolicy policy;
  private final NotificationService notices;
  private final UploadedFileValidator validator;
  private final Clock clock;
  private final AdminAudit audit;

  private static final Set<String> TAGS =
      Set.of(
          "PUNCTUALITY",
          "WORKMANSHIP",
          "PROFESSIONALISM",
          "PRICING",
          "CLEANLINESS",
          "COMMUNICATION");

  enum Target {
    REVIEW,
    RESPONSE
  }

  enum Decision {
    HIDE,
    RESTORE,
    DISMISS
  }

  record Draft(
      BigDecimal rating,
      String feedback,
      List<String> tags,
      Boolean replacePhotos,
      Integer revision) {}

  record Reply(String text, int revision) {}

  record Report(Target target, String reason, int revision) {}

  record Moderation(Target target, Decision decision, String reason, int revision) {}

  record State(
      long id,
      long customer,
      long worker,
      Instant created,
      int revision,
      boolean hidden,
      String response,
      boolean responseHidden) {}

  private static void valid(boolean ok) {
    if (!ok) throw new ApiException(ErrorCode.VALIDATION_ERROR);
  }

  private static void require(boolean ok) {
    if (!ok) throw new ApiException(ErrorCode.REVIEW_CONFLICT);
  }

  private static String clean(String text, int limit, boolean optional) {
    String value = text == null ? "" : text.strip();
    valid(
        (optional || !value.isBlank())
            && value.length() <= limit
            && value.chars().noneMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r'));
    return value;
  }

  private static String published(String text, int limit, boolean optional) {
    String value = clean(text, limit, optional);
    valid(!value.matches("(?s).*(?:[\\w.+-]+@[\\w.-]+\\.[a-zA-Z]{2,}|(?:[0-9][ .()-]*){9,}).*"));
    return value;
  }

  private State lock(long id, int revision) {
    var row =
        db.sql(
                """
                SELECT r.*,b.customer_id,w.user_id FROM booking_reviews r JOIN bookings b ON b.id=r.booking_id
                JOIN worker_profiles w ON w.id=b.worker_profile_id WHERE r.id=? FOR UPDATE OF r
                """)
            .param(id)
            .query((rs, i) ->
                new State(
                    id,
                    rs.getLong("customer_id"),
                    rs.getLong("user_id"),
                    read(rs, "created_at"),
                    rs.getInt("revision"),
                    rs.getBoolean("hidden"),
                    rs.getString("response"),
                    rs.getBoolean("response_hidden")))
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    require(row.revision == revision);
    return row;
  }

  private long event(long id, long actor, String action, Target target, String reason) {
    db.sql(
            """
            INSERT INTO review_events(review_id,actor_id,action,target,reason,created_at,snapshot)
            SELECT id,?,?,?,?,?,JSON_OBJECT('rating',rating,'feedback',feedback,'tags',tags,'photos',photo_version,
            'response',response,'hidden',hidden,'responseHidden',response_hidden,'revision',revision)
            FROM booking_reviews WHERE id=?
            """)
        .params(actor, action, target.name(), reason, write(clock.instant()), id)
        .update();
    return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
  }

  void save(long customer, long booking, Draft draft, List<MultipartFile> photos, boolean edit) {
    long worker = policy.owner(customer, booking, true);
    var existing =
        db.sql("SELECT id FROM booking_reviews WHERE booking_id=?")
            .param(booking)
            .query(Long.class)
            .optional();
    require(existing.isPresent() == edit);
    var tags = draft.tags == null ? List.<String>of() : draft.tags;
    valid(
        draft.rating != null
            && draft.rating.stripTrailingZeros().scale() <= 0
            && draft.rating.compareTo(BigDecimal.ONE) >= 0
            && draft.rating.compareTo(BigDecimal.valueOf(5)) <= 0
            && tags.stream().allMatch(t -> t != null && TAGS.contains(t))
            && tags.size() == new HashSet<>(tags).size()
            && photos.size() <= 4);
    String feedback = published(draft.feedback, 1500, true);
    String names = String.join(",", tags);
    long id;
    int version = 1;
    if (edit) {
      valid(draft.revision != null);
      id = existing.orElseThrow();
      State current = lock(id, draft.revision);
      require(!current.hidden && policy.editable(current.created));
      version = current.revision + 1;
      db.sql(
              """
              UPDATE booking_reviews SET rating=?,feedback=?,tags=?,revision=revision+1,
              photo_version=IF(?,?,photo_version) WHERE id=?
              """)
          .params(
              draft.rating.intValueExact(),
              feedback,
              names,
              Boolean.TRUE.equals(draft.replacePhotos) || !photos.isEmpty(),
              version,
              id)
          .update();
    } else {
      require(policy.eligible(booking));
      db.sql(
              "INSERT INTO booking_reviews(booking_id,rating,feedback,tags,created_at) VALUES(?,?,?,?,?)")
          .params(booking, draft.rating.intValueExact(), feedback, names, write(clock.instant()))
          .update();
      id = db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }
    for (var file : photos) {
      var errors = new HashMap<String, String>();
      var image = validator.validate(file, Set.of(FileKind.PNG, FileKind.JPEG), "photos", errors);
      if (image == null) throw new ApiException(ErrorCode.VALIDATION_ERROR, errors);
      var photo = PhotoSanitizer.png(image.content(), image.kind(), 1280, "photos");
      db.sql("INSERT INTO review_photos(review_id,photo_version,content) VALUES(?,?,?)")
          .params(id, version, photo.content())
          .update();
    }
    event(id, customer, edit ? "EDIT" : "CREATE", Target.REVIEW, "");
    if (!edit)
      notices.notify(
          worker,
          customer,
          new Notice("review:" + id, "Bạn có đánh giá mới từ khách hàng", "/worker/reviews"),
          clock.instant());
  }

  void reply(long worker, long id, Reply reply, String action) {
    var row = lock(id, reply.revision);
    if (row.worker != worker) throw new ApiException(ErrorCode.FORBIDDEN);
    boolean create = action.equals("REPLY");
    require(!row.hidden && !row.responseHidden && create == (row.response == null));
    if (action.equals("DELETE"))
      db.sql("UPDATE booking_reviews SET response=NULL,revision=revision+1 WHERE id=?")
          .param(id)
          .update();
    else
      db.sql("UPDATE booking_reviews SET response=?,revision=revision+1 WHERE id=?")
          .params(published(reply.text, 1000, false), id)
          .update();
    event(id, worker, action, Target.RESPONSE, "");
    if (create)
      notices.notify(
          row.customer,
          worker,
          new Notice("response:" + id, "Thợ đã phản hồi đánh giá của bạn", "/customer/reviews"),
          clock.instant());
  }

  void report(long actor, long id, Report report) {
    State row = lock(id, report.revision);
    valid(report.target != null);
    boolean response = report.target == Target.RESPONSE;
    require(!row.hidden && (!response || row.response != null && !row.responseHidden));
    if (actor == (response ? row.worker : row.customer))
      throw new ApiException(ErrorCode.FORBIDDEN);
    String reason = clean(report.reason, 500, false);
    require(
        db.sql(
                "SELECT id FROM review_reports WHERE review_id=? AND reporter_id=? AND active_target=?")
            .params(id, actor, report.target.name())
            .query(Long.class)
            .optional()
            .isEmpty());
    db.sql(
            "INSERT INTO review_reports(review_id,reporter_id,target,reason,created_at) VALUES(?,?,?,?,?)")
        .params(id, actor, report.target.name(), reason, write(clock.instant()))
        .update();
    event(id, actor, "REPORT", report.target, reason);
    // One alert per reported item until it is decided; repeated reports do not alert again.
    long open =
        db.sql("SELECT COUNT(*) FROM review_reports WHERE review_id=? AND active_target=?")
            .params(id, report.target.name())
            .query(Long.class)
            .single();
    if (open == 1) {
      var admins =
          db.sql("SELECT id FROM users WHERE role='ADMIN' AND status='ACTIVE' ORDER BY id")
              .query(Long.class)
              .list();
      long round =
          db.sql("SELECT COUNT(*) FROM review_events WHERE review_id=? AND action='REPORT'")
              .param(id)
              .query(Long.class)
              .single();
      for (long admin : admins)
        notices.notify(
            admin,
            actor,
            new Notice(
                "review-report:" + id + ":" + report.target + ":" + round,
                "Có " + (response ? "phản hồi" : "đánh giá") + " bị báo cáo cần kiểm duyệt",
                "/admin/reviews"),
            clock.instant());
    }
  }

  void moderate(long admin, long id, Moderation command) {
    var row = lock(id, command.revision);
    valid(command.target != null && command.decision != null);
    String reason = clean(command.reason, 500, false);
    boolean response = command.target == Target.RESPONSE;
    boolean hide = command.decision == Decision.HIDE;
    boolean dismiss = command.decision == Decision.DISMISS;
    if (!dismiss) {
      require(!response || row.response != null);
      require(hide != (response ? row.responseHidden : row.hidden));
      String column = response ? "response_hidden" : "hidden";
      db.sql("UPDATE booking_reviews SET " + column + "=?,revision=revision+1 WHERE id=?")
          .params(hide, id)
          .update();
    }
    long audit = event(id, admin, command.decision.name(), command.target, reason);
    this.audit.record(
        AdminAudit.Entry.of(
                admin,
                "REVIEW_" + command.decision.name(),
                AdminAudit.Category.REVIEW,
                "REVIEW",
                id)
            .reason(reason)
            .change(
                "target="
                    + command.target
                    + ", hidden="
                    + (response ? row.responseHidden : row.hidden),
                "target="
                    + command.target
                    + ", hidden="
                    + (dismiss ? (response ? row.responseHidden : row.hidden) : hide))
            .outcome(command.decision.name()));
    var reporters =
        db.sql("SELECT reporter_id FROM review_reports WHERE review_id=? AND active_target=?")
            .params(id, command.target.name())
            .query(Long.class)
            .list();
    require(!dismiss || !reporters.isEmpty());
    db.sql("UPDATE review_reports SET resolved_event=? WHERE review_id=? AND active_target=?")
        .params(audit, id, command.target.name())
        .update();
    String title =
        (response ? "Phản hồi" : "Đánh giá")
            + (dismiss
                ? " đã được kiểm tra và giữ nguyên"
                : hide ? " đã bị ẩn" : " đã được khôi phục");
    if (!dismiss) {
      notifyDecision(row.worker, admin, audit, title, "/worker/reviews");
      notifyDecision(row.customer, admin, audit, title, "/customer/reviews");
    }
    for (long reporter : reporters)
      if (dismiss || reporter != row.worker && reporter != row.customer) {
        String role =
            db.sql("SELECT role FROM users WHERE id=?")
                .param(reporter)
                .query(String.class)
                .single();
        notifyDecision(
            reporter,
            admin,
            audit,
            title,
            role.equals("WORKER") ? "/worker/notifications" : "/customer/notifications");
      }
  }

  private void notifyDecision(long user, long admin, long audit, String title, String path) {
    notices.notify(
        user, admin, new Notice("review-decision:" + audit, title, path), clock.instant());
  }
}
