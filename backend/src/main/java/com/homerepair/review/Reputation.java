package com.homerepair.review;

import com.homerepair.common.exception.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
class Reputation {
  private final JdbcClient db;
  static final String DIRECTORY =
      """
      FROM worker_profiles w JOIN users u ON u.id=w.user_id
      JOIN worker_verification_applications a ON a.id=w.approved_application_id
      WHERE u.status='ACTIVE' AND w.verification_status='APPROVED'
      """;

  record Score(Double average, long count) {}

  record Summary(
      Score score,
      Map<Integer, Long> distribution,
      long completed,
      Double completionRate,
      List<String> positiveTags) {}

  record Card(long id, String name, int years, Score score) {}

  private static Score score(long sum, long count) {
    return new Score(count == 0 ? null : Math.round(100.0 * sum / count) / 100.0, count);
  }

  void check(long worker) {
    db.sql("SELECT w.id " + DIRECTORY + " AND w.id=?")
        .param(worker)
        .query(Long.class)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  long profile(long user) {
    return db.sql("SELECT id FROM worker_profiles WHERE user_id=?")
        .param(user)
        .query(Long.class)
        .single();
  }

  List<Card> directory(int page) {
    return db.sql(
            """
            SELECT w.id,a.full_name,a.years_of_experience,s.points,s.n
            FROM worker_profiles w JOIN users u ON u.id=w.user_id
            JOIN worker_verification_applications a ON a.id=w.approved_application_id
            LEFT JOIN (SELECT b.worker_profile_id,SUM(r.rating) points,COUNT(*) n
            FROM bookings b JOIN booking_reviews r ON r.booking_id=b.id WHERE r.hidden=0 GROUP BY b.worker_profile_id) s
            ON s.worker_profile_id=w.id
            WHERE u.status='ACTIVE' AND w.verification_status='APPROVED'
            ORDER BY w.availability ASC,w.id DESC LIMIT 13 OFFSET ?
            """)
        .param(Math.max(0L, page) * 12)
        .query((r, i) ->
            new Card(r.getLong(1), r.getString(2), r.getInt(3), score(r.getLong(4), r.getLong(5))))
        .list();
  }

  Summary summary(long worker) {
    check(worker);
    var distribution = new TreeMap<Integer, Long>();
    var tags = new TreeMap<String, Long>();
    for (int i = 1; i <= 5; i++) distribution.put(i, 0L);
    var groups =
        db.sql(
                """
                SELECT rating,tags,COUNT(*) n FROM booking_reviews r JOIN bookings b ON b.id=r.booking_id
                WHERE b.worker_profile_id=? AND r.hidden=0 GROUP BY rating,tags
                """)
            .param(worker)
            .query((r, i) -> new Group(r.getInt(1), r.getString(2), r.getLong(3)))
            .list();
    long count = 0, sum = 0;
    for (var g : groups) {
      distribution.merge(g.rating, g.n, Long::sum);
      count += g.n;
      sum += g.rating * g.n;
      if (g.rating >= 4 && !g.tags.isEmpty())
        for (String tag : g.tags.split(",")) tags.merge(tag, g.n, Long::sum);
    }
    var common =
        tags.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(3)
            .map(Map.Entry::getKey)
            .toList();
    var totals =
        db.sql(
                """
                SELECT SUM(status='COMPLETED'),COUNT(*) FROM bookings WHERE worker_profile_id=?
                AND (status='COMPLETED' OR (status='CANCELLED' AND closure_reason IN ('WORKER_CANCELLED','WORKER_NO_SHOW')))
                """)
            .param(worker)
            .query((r, i) -> new long[] {r.getLong(1), r.getLong(2)})
            .single();
    return new Summary(
        score(sum, count),
        distribution,
        totals[0],
        totals[1] == 0 ? null : Math.round(1000.0 * totals[0] / totals[1]) / 10.0,
        common);
  }

  private record Group(int rating, String tags, long n) {}
}
