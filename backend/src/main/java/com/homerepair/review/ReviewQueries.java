package com.homerepair.review;

import static com.homerepair.common.persistence.DatabaseUtc.*;

import com.homerepair.common.exception.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
class ReviewQueries {
  private final JdbcClient db;
  private final ReviewPolicy policy;
  private final Reputation reputation;

  enum View {
    PUBLIC,
    CUSTOMER,
    WORKER,
    ADMIN
  }

  enum Sort {
    NEWEST,
    OLDEST,
    HIGHEST,
    LOWEST
  }

  enum Status {
    ALL,
    PUBLISHED,
    HIDDEN,
    REPORTED,
    UNANSWERED
  }

  record Filter(
      Integer rating,
      Sort sort,
      Status status,
      String q,
      Long worker,
      LocalDate from,
      LocalDate until,
      Integer page) {}

  record Entry(
      long id,
      int revision,
      long workerId,
      String workerName,
      String author,
      int rating,
      String feedback,
      List<String> tags,
      List<Long> photos,
      Instant created,
      String response,
      boolean hidden,
      boolean responseHidden,
      @com.fasterxml.jackson.annotation.JsonInclude(
              com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
          Long booking,
      boolean editable,
      List<Log> history) {}

  record Log(
      String action,
      String target,
      String reason,
      Instant at,
      long actor,
      boolean open,
      String content) {}

  record Page(List<Entry> items, boolean more, Reputation.Summary summary) {}

  record BookingReview(boolean eligible, Entry review) {}

  static final String SELECT =
      """
      SELECT r.*,b.worker_profile_id,COALESCE(a.full_name,u.full_name) worker_name,
      CONCAT(LEFT(TRIM(c.full_name),1),'***') author,
      (SELECT GROUP_CONCAT(p.id ORDER BY p.id) FROM review_photos p WHERE p.review_id=r.id AND p.photo_version=r.photo_version) photos
      FROM booking_reviews r JOIN bookings b ON b.id=r.booking_id
      JOIN users c ON c.id=b.customer_id
      JOIN worker_profiles w ON w.id=b.worker_profile_id JOIN users u ON u.id=w.user_id
      LEFT JOIN worker_verification_applications a ON a.id=w.approved_application_id WHERE 1=1
      """;

  List<Log> history(long id) {
    return db.sql(
            """
            SELECT action,target,reason,created_at,actor_id,0 pending,id,
            CASE WHEN target='REVIEW' THEN CONCAT(snapshot->>'$.rating',' ★ ',snapshot->>'$.feedback')
            ELSE NULLIF(snapshot->>'$.response','null') END AS content FROM review_events WHERE review_id=? AND action<>'REPORT'
            UNION ALL SELECT 'REPORT',target,reason,created_at,reporter_id,resolved_event IS NULL,id,NULL FROM review_reports WHERE review_id=?
            ORDER BY created_at DESC,id DESC
            """)
        .params(id, id)
        .query((rs, i) ->
            new Log(
                rs.getString(1),
                rs.getString(2),
                rs.getString(3),
                read(rs, "created_at"),
                rs.getLong(5),
                rs.getBoolean(6),
                rs.getString(8)))
        .list();
  }

  Entry map(ResultSet rs, View view) throws SQLException {
    long id = rs.getLong("id");
    boolean customer = view == View.CUSTOMER, admin = view == View.ADMIN;
    boolean hidden = rs.getBoolean("hidden"), responseHidden = rs.getBoolean("response_hidden");
    var created = read(rs, "created_at");
    String tags = rs.getString("tags"), photos = rs.getString("photos");
    return new Entry(
        id,
        rs.getInt("revision"),
        rs.getLong("worker_profile_id"),
        rs.getString("worker_name"),
        rs.getString("author"),
        rs.getInt("rating"),
        rs.getString("feedback"),
        tags.isEmpty() ? List.of() : List.of(tags.split(",")),
        photos == null ? List.of() : Arrays.stream(photos.split(",")).map(Long::valueOf).toList(),
        created,
        (responseHidden || hidden) && !admin ? null : rs.getString("response"),
        hidden,
        responseHidden && view != View.PUBLIC,
        customer ? rs.getLong("booking_id") : null,
        customer && !hidden && policy.editable(created),
        admin ? history(id) : List.of());
  }

  BookingReview booking(long customer, long booking) {
    policy.owner(customer, booking, false);
    var item =
        db.sql(SELECT + " AND b.id=?")
            .param(booking)
            .query((r, i) -> map(r, View.CUSTOMER))
            .optional();
    return new BookingReview(item.isEmpty() && policy.eligible(booking), item.orElse(null));
  }

  Page list(View view, long user, Filter f) {
    String sql = SELECT;
    var args = new ArrayList<Object>();
    Reputation.Summary summary = null;
    if (view == View.CUSTOMER) {
      sql += " AND b.customer_id=?";
      args.add(user);
    }
    if (view == View.PUBLIC || view == View.WORKER) {
      long profile = view == View.PUBLIC ? user : reputation.profile(user);
      summary = reputation.summary(profile);
      sql += " AND b.worker_profile_id=? AND r.hidden=0";
      args.add(profile);
      if (view == View.WORKER && f.status == Status.UNANSWERED) sql += " AND r.response IS NULL";
    }
    if (f.rating != null) {
      sql += " AND r.rating=?";
      args.add(f.rating);
    }
    if (view == View.ADMIN) {
      if (f.worker != null) {
        sql += " AND w.id=?";
        args.add(f.worker);
      }
      if (f.q != null && !f.q.isBlank()) {
        sql +=
            " AND (LOCATE(?,r.feedback)>0 OR LOCATE(?,r.response)>0 OR LOCATE(?,COALESCE(a.full_name,u.full_name))>0)";
        args.addAll(Collections.nCopies(3, f.q.strip()));
      }
      var zone = ZoneId.of("Asia/Ho_Chi_Minh");
      if (f.from != null) {
        sql += " AND r.created_at>=?";
        args.add(write(f.from.atStartOfDay(zone).toInstant()));
      }
      if (f.until != null) {
        sql += " AND r.created_at<?";
        args.add(write(f.until.plusDays(1).atStartOfDay(zone).toInstant()));
      }
      if (f.status == Status.REPORTED)
        sql +=
            " AND EXISTS (SELECT 1 FROM review_reports rr WHERE rr.review_id=r.id AND rr.resolved_event IS NULL)";
      if (f.status == Status.HIDDEN) sql += " AND (r.hidden OR r.response_hidden)";
      if (f.status == Status.PUBLISHED) sql += " AND NOT r.hidden AND NOT r.response_hidden";
    }
    sql +=
        " ORDER BY "
            + switch (f.sort == null ? Sort.NEWEST : f.sort) {
              case HIGHEST -> "r.rating DESC,r.id DESC";
              case LOWEST -> "r.rating ASC,r.id DESC";
              case OLDEST -> "r.created_at,r.id";
              case NEWEST -> "r.created_at DESC,r.id DESC";
            };
    args.add(f.page == null ? 0L : Math.max(0L, f.page) * 10);
    var items =
        db.sql(sql + " LIMIT 11 OFFSET ?").params(args).query((r, i) -> map(r, view)).list();
    return new Page(items.stream().limit(10).toList(), items.size() > 10, summary);
  }

  byte[] photo(long profile, long photo, boolean admin) {
    String sql =
        """
        SELECT p.content FROM review_photos p JOIN booking_reviews r ON r.id=p.review_id AND r.photo_version=p.photo_version
        JOIN bookings b ON b.id=r.booking_id WHERE p.id=? AND b.worker_profile_id=?
        """;
    if (!admin) {
      reputation.check(profile);
      sql += " AND NOT r.hidden";
    }
    return db.sql(sql)
        .params(photo, profile)
        .query((r, i) -> r.getBytes(1))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }
}
