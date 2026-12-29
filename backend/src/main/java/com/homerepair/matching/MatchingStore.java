package com.homerepair.matching;

import com.homerepair.audit.AdminAudit;
import com.homerepair.common.exception.*;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.matching.MatchingModel.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class MatchingStore {
  private final JdbcClient db;
  private final JsonMapper json;
  private final Clock clock;
  private final AdminAudit audit;

  record Version(int version, Policy settings, String reason, Long adminId, Instant changedAt) {}

  record Run(long requestId, int version, String scope, Instant createdAt, Match[] results) {}

  record Dashboard(List<Version> versions, List<Run> runs, long shown, long chosen) {}

  private List<Version> versions(int limit) {
    return db.sql("SELECT * FROM matching_policies ORDER BY version DESC LIMIT ?")
        .param(limit)
        .query((r, i) ->
            new Version(
                r.getInt("version"),
                json.readValue(r.getString("settings"), Policy.class),
                r.getString("reason"),
                r.getObject("admin_id", Long.class),
                DatabaseUtc.read(r, "changed_at")))
        .list();
  }

  Version current() {
    return versions(1).getFirst();
  }

  @Transactional
  public void update(long admin, int version, Policy settings, String reason) {
    var old = current();
    if (version != old.version()) throw new ApiException(ErrorCode.SETTINGS_CONFLICT);
    String value = json.writeValueAsString(settings);
    try {
      db.sql(
              "INSERT INTO matching_policies(version,settings,admin_id,reason,changed_at) VALUES (?,?,?,?,?)")
          .params(version + 1, value, admin, reason.strip(), DatabaseUtc.write(clock.instant()))
          .update();
    } catch (DuplicateKeyException ex) {
      throw new ApiException(ErrorCode.SETTINGS_CONFLICT);
    }
    audit.record(
        AdminAudit.Entry.of(
                admin,
                "SETTING_CHANGED",
                AdminAudit.Category.POLICY,
                "MATCHING",
                (long) version + 1)
            .reason(reason)
            .change(json.writeValueAsString(old.settings()), value));
  }

  void log(long request, Version version, String scope, List<Match> matches) {
    Match best = matches.isEmpty() ? null : matches.getFirst();
    String snapshot = json.writeValueAsString(matches);
    // Repeated polls and sort changes do not represent new recommendations.
    var previous =
        db.sql(
                "SELECT policy_version,results FROM matching_history WHERE scope=? AND request_id=? ORDER BY id DESC LIMIT 1")
            .params(scope, request)
            .query((r, i) ->
                r.getInt(1) == version.version()
                    && Arrays.equals(
                        json.readValue(r.getString(2), Match[].class),
                        matches.toArray(Match[]::new)))
            .optional();
    if (previous.orElse(false)) return;
    db.sql(
            "INSERT INTO matching_history(request_id,policy_version,scope,best_worker,best_quote,results,created_at) VALUES (?,?,?,?,?,?,?)")
        .params(
            request,
            version.version(),
            scope,
            best == null ? null : best.profileId(),
            best == null ? null : best.quotationId(),
            snapshot,
            DatabaseUtc.write(clock.instant()))
        .update();
  }

  Dashboard dashboard() {
    var runs =
        db.sql("SELECT * FROM matching_history ORDER BY id DESC LIMIT 20")
            .query((r, i) ->
                new Run(
                    r.getLong("request_id"),
                    r.getInt("policy_version"),
                    r.getString("scope"),
                    DatabaseUtc.read(r, "created_at"),
                    json.readValue(r.getString("results"), Match[].class)))
            .list();
    var totals =
        db.sql(
                """
                SELECT COUNT(h.best_quote),COALESCE(SUM(h.best_quote=s.accepted_quotation_id),0)
                FROM (SELECT request_id,MAX(id) last_id FROM matching_history WHERE scope='QUOTES' GROUP BY request_id) latest
                JOIN matching_history h ON h.id=latest.last_id JOIN service_requests s ON s.id=h.request_id
                """)
            .query((r, i) -> new long[] {r.getLong(1), r.getLong(2)})
            .single();
    return new Dashboard(versions(30), runs, totals[0], totals[1]);
  }
}
