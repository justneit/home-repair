package com.homerepair.dispute;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.PhotoSanitizer;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.web.multipart.MultipartFile;

/** SQL access for dispute cases, their timeline entries and evidence files. */
@Repository
class DisputeStore {

  static final Set<String> ACTIVE = Set.of("OPEN", "UNDER_REVIEW", "AWAITING_EVIDENCE");
  static final String ACTIVE_SQL = "('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')";
  static final int MAX_FILES_PER_ENTRY = 5;
  static final int MAX_FILES_PER_PARTY = 20;
  private static final String STORAGE_AREA = "dispute-evidence";

  record CaseRow(
      long id,
      long bookingId,
      long requestId,
      long customerId,
      long workerUserId,
      long openedById,
      String openedByRole,
      String category,
      String description,
      String desiredOutcome,
      String status,
      String bookingStatusAtOpen,
      boolean serviceSuspended,
      Long paymentDisputeId,
      String evidenceRequestedFrom,
      Instant evidenceDueAt,
      Long assignedAdminId,
      String outcome,
      String resolutionSummary,
      String resolutionActions,
      Long resolvedById,
      Instant resolvedAt,
      Instant closedAt,
      int revision,
      Instant createdAt,
      Instant updatedAt) {

    boolean active() {
      return ACTIVE.contains(status);
    }

    /** CUSTOMER, WORKER, or null if the user is not a participant. */
    String roleOf(long userId) {
      if (userId == customerId) return "CUSTOMER";
      if (userId == workerUserId) return "WORKER";
      return null;
    }
  }

  record Entry(
      long id,
      Long authorId,
      String authorRole,
      String authorName,
      String kind,
      String visibility,
      String body,
      String fromStatus,
      String toStatus,
      Instant createdAt) {}

  record Attachment(
      long id, long entryId, long uploadedById, String contentType, long sizeBytes, Instant at) {}

  private final JdbcClient db;
  private final FileStorageService storage;
  private final UploadedFileValidator validator;

  DisputeStore(JdbcClient db, FileStorageService storage, UploadedFileValidator validator) {
    this.db = db;
    this.storage = storage;
    this.validator = validator;
  }

  CaseRow get(long id) {
    return db.sql("SELECT * FROM dispute_cases WHERE id = ?")
        .param(id)
        .query(DisputeStore::row)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  CaseRow lock(long id) {
    return db.sql("SELECT * FROM dispute_cases WHERE id = ? FOR UPDATE")
        .param(id)
        .query(DisputeStore::row)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  List<CaseRow> activeForBooking(long bookingId) {
    return db.sql("SELECT * FROM dispute_cases WHERE booking_id = ? AND status IN " + ACTIVE_SQL)
        .param(bookingId)
        .query(DisputeStore::row)
        .list();
  }

  long insertCase(
      long bookingId,
      long requestId,
      long customerId,
      long workerUserId,
      long openedById,
      String role,
      String category,
      String description,
      String desiredOutcome,
      String bookingStatus,
      boolean serviceSuspended,
      Instant now) {
    var key = new GeneratedKeyHolder();
    try {
      db.sql(
              """
              INSERT INTO dispute_cases
                (booking_id, service_request_id, customer_id, worker_user_id, opened_by_id,
                 opened_by_role, category, description, desired_outcome, status,
                 booking_status_at_open, service_suspended, created_at, updated_at)
              VALUES (?,?,?,?,?,?,?,?,?,'OPEN',?,?,?,?)
              """)
          .params(
              bookingId,
              requestId,
              customerId,
              workerUserId,
              openedById,
              role,
              category,
              description,
              desiredOutcome,
              bookingStatus,
              serviceSuspended,
              DatabaseUtc.write(now),
              DatabaseUtc.write(now))
          .update(key, "id");
    } catch (org.springframework.dao.DuplicateKeyException ex) {
      throw new ApiException(ErrorCode.DISPUTE_ALREADY_OPEN);
    }
    return key.getKey().longValue();
  }

  long entry(
      long caseId,
      Long authorId,
      String role,
      String kind,
      String visibility,
      String body,
      String from,
      String to,
      Instant now) {
    var key = new GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO dispute_case_entries
              (case_id, author_id, author_role, kind, visibility, body, from_status, to_status, created_at)
            VALUES (?,?,?,?,?,?,?,?,?)
            """)
        .params(caseId, authorId, role, kind, visibility, body, from, to, DatabaseUtc.write(now))
        .update(key, "id");
    return key.getKey().longValue();
  }

  /** Changes the status (and revision) of a locked case and records the change in the timeline. */
  void status(CaseRow c, String to, Long actorId, String role, String note, Instant now) {
    db.sql(
            "UPDATE dispute_cases SET status = ?, revision = revision + 1, updated_at = ? WHERE id = ?")
        .params(to, DatabaseUtc.write(now), c.id())
        .update();
    entry(c.id(), actorId, role, "STATUS_CHANGE", "ALL", note, c.status(), to, now);
  }

  void touch(long caseId, Instant now) {
    db.sql("UPDATE dispute_cases SET revision = revision + 1, updated_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), caseId)
        .update();
  }

  /** Validates uploads (images only); problems are reported together under "files". */
  List<ValidatedFile> validate(List<MultipartFile> files) {
    List<ValidatedFile> result = new ArrayList<>();
    if (files == null) return result;
    var nonEmpty = files.stream().filter(f -> f != null && !f.isEmpty()).toList();
    if (nonEmpty.size() > MAX_FILES_PER_ENTRY) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("files", "Tối đa " + MAX_FILES_PER_ENTRY + " ảnh mỗi lần gửi."));
    }
    Map<String, String> errors = new LinkedHashMap<>();
    for (MultipartFile file : nonEmpty) {
      var valid = validator.validate(file, UploadedFileValidator.IMAGES, "files", errors);
      if (valid != null) {
        result.add(PhotoSanitizer.withoutMetadata(valid.content(), valid.kind(), 2048, "files"));
      }
    }
    if (!errors.isEmpty()) throw new ApiException(ErrorCode.VALIDATION_ERROR, errors);
    return result;
  }

  void store(long caseId, long entryId, long userId, List<ValidatedFile> files, Instant now) {
    if (files.isEmpty()) return;
    long existing =
        db.sql(
                "SELECT COUNT(*) FROM dispute_case_attachments WHERE case_id = ? AND uploaded_by_id = ?")
            .params(caseId, userId)
            .query(Long.class)
            .single();
    if (existing + files.size() > MAX_FILES_PER_PARTY) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("files", "Mỗi bên gửi tối đa " + MAX_FILES_PER_PARTY + " ảnh cho một hồ sơ."));
    }
    for (ValidatedFile file : files) {
      String key = storage.store(STORAGE_AREA, file);
      db.sql(
              """
              INSERT INTO dispute_case_attachments
                (case_id, entry_id, uploaded_by_id, storage_key, content_type, size_bytes, created_at)
              VALUES (?,?,?,?,?,?,?)
              """)
          .params(
              caseId,
              entryId,
              userId,
              key,
              file.kind().contentType(),
              file.content().length,
              DatabaseUtc.write(now))
          .update();
    }
  }

  /**
   * Timeline entries visible to a viewer: {@code null} viewer role = administrator (everything);
   * participants see shared entries and entries addressed to their side only.
   */
  List<Entry> entries(long caseId, String viewerRole) {
    return db.sql(
            """
            SELECT e.*, u.full_name FROM dispute_case_entries e LEFT JOIN users u ON u.id = e.author_id
            WHERE e.case_id = ? AND (? IS NULL OR e.visibility IN ('ALL', ?)) ORDER BY e.id
            """)
        .params(caseId, viewerRole, viewerRole)
        .query((rs, n) ->
            new Entry(
                rs.getLong("id"),
                rs.getObject("author_id", Long.class),
                rs.getString("author_role"),
                rs.getString("full_name"),
                rs.getString("kind"),
                rs.getString("visibility"),
                rs.getString("body"),
                rs.getString("from_status"),
                rs.getString("to_status"),
                DatabaseUtc.read(rs, "created_at")))
        .list();
  }

  /** Attachments: all for administrators ({@code uploader == null}), own uploads otherwise. */
  List<Attachment> attachments(long caseId, Long uploader) {
    return db.sql(
            """
            SELECT * FROM dispute_case_attachments WHERE case_id = ?
              AND (? IS NULL OR uploaded_by_id = ?) ORDER BY id
            """)
        .params(caseId, uploader, uploader)
        .query((rs, n) ->
            new Attachment(
                rs.getLong("id"),
                rs.getLong("entry_id"),
                rs.getLong("uploaded_by_id"),
                rs.getString("content_type"),
                rs.getLong("size_bytes"),
                DatabaseUtc.read(rs, "created_at")))
        .list();
  }

  record FileData(byte[] content, String contentType) {}

  FileData file(long caseId, long attachmentId, Long uploader) {
    return db.sql(
            """
            SELECT storage_key, content_type FROM dispute_case_attachments
            WHERE id = ? AND case_id = ? AND (? IS NULL OR uploaded_by_id = ?)
            """)
        .params(attachmentId, caseId, uploader, uploader)
        .query((rs, n) -> new FileData(storage.read(rs.getString(1)), rs.getString(2)))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  static CaseRow row(ResultSet rs, int n) throws SQLException {
    return new CaseRow(
        rs.getLong("id"),
        rs.getLong("booking_id"),
        rs.getLong("service_request_id"),
        rs.getLong("customer_id"),
        rs.getLong("worker_user_id"),
        rs.getLong("opened_by_id"),
        rs.getString("opened_by_role"),
        rs.getString("category"),
        rs.getString("description"),
        rs.getString("desired_outcome"),
        rs.getString("status"),
        rs.getString("booking_status_at_open"),
        rs.getBoolean("service_suspended"),
        rs.getObject("payment_dispute_id", Long.class),
        rs.getString("evidence_requested_from"),
        DatabaseUtc.read(rs, "evidence_due_at"),
        rs.getObject("assigned_admin_id", Long.class),
        rs.getString("outcome"),
        rs.getString("resolution_summary"),
        rs.getString("resolution_actions"),
        rs.getObject("resolved_by_id", Long.class),
        DatabaseUtc.read(rs, "resolved_at"),
        DatabaseUtc.read(rs, "closed_at"),
        rs.getInt("revision"),
        DatabaseUtc.read(rs, "created_at"),
        DatabaseUtc.read(rs, "updated_at"));
  }
}
