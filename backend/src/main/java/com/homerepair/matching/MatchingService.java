package com.homerepair.matching;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.service.WorkerSchedule;
import com.homerepair.common.exception.*;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.customer.service.CustomerAccountAccess;
import com.homerepair.finance.policy.*;
import com.homerepair.finance.wallet.*;
import com.homerepair.matching.MatchingModel.*;
import com.homerepair.quotation.dto.QuotationForm;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.repository.ServiceRequestRepository;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchingService {
  private final JdbcClient db;
  private final Clock clock;
  private final FinancePolicyService policies;
  private final CustomerAccountAccess accounts;
  private final ServiceRequestRepository requests;
  private final MatchingStore store;
  private final WorkerSchedule schedule;
  private final QuotationRepository quotations;

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public List<Match> recommendations(AuthenticatedUser p, Long id) {
    var owner = accounts.read(p);
    var request =
        requests
            .findByIdAndCustomerId(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return rank(request, quotations.findByRequestIdAndStatus(id, QuotationStatus.SUBMITTED), false)
        .top();
  }

  public record Ranking(List<Match> all, List<Match> top) {}

  // Use the same JPA LocalTime mapping as acceptance. Raw MySQL TIME values can
  // differ from the Vietnam wall clock depending on the JVM and JDBC time zones.
  private Set<Long> blockedQuotes(List<Quotation> items, Instant now) {
    var active = new HashMap<Long, Quotation>();
    var blocked = new HashSet<Long>();
    for (var q : items) {
      if (!q.isActive()) continue;
      if (q.expired(now)) blocked.add(q.getId());
      else active.put(q.getWorker().getId(), q);
    }
    for (var slot : schedule.reservations(active.keySet())) {
      var q = active.get(slot.workerId());
      if (WorkerSchedule.overlaps(
          slot,
          Booking.instantOf(q.getAppointmentDate(), q.getAppointmentTime()),
          q.getDurationMinutes())) blocked.add(q.getId());
    }
    return blocked;
  }

  public Ranking rank(ServiceRequest request, List<Quotation> items, boolean quotes) {
    Instant now = clock.instant();
    if (!request.getStatus().isOpenForQuotations()
        || request.due(now)
        || !request.getCategory().isActive()) return new Ranking(List.of(), List.of());
    var blocked = blockedQuotes(items, now);
    var version = store.current();
    var policy = version.settings();
    var finance = policies.current();
    var address = request.getAddress();

    List<Match> ranked;
    try (var rows =
        db
            .sql(
                """
                SELECT w.*,p.id profile,a.full_name,o.latitude,o.longitude,q.id quote,q.revision,q.labor_cost,
                  (q.id IS NOT NULL AND s.schedule_type='SPECIFIC' AND
                    (q.appointment_date<>s.preferred_date OR q.appointment_time<>s.preferred_time)) different_time,
                  EXISTS(SELECT 1 FROM worker_debts d WHERE d.wallet_id=w.id AND d.status='OPEN'
                    AND d.due_at<:now AND d.outstanding_amount>0) overdue,
                  h.*
                FROM service_requests s
                JOIN worker_application_categories c ON c.category_id=s.service_category_id
                JOIN worker_verification_applications a ON a.id=c.application_id AND a.status='APPROVED'
                JOIN worker_profiles p ON p.approved_application_id=a.id AND a.worker_profile_id=p.id
                JOIN users u ON u.id=p.user_id AND u.status='ACTIVE' AND u.role='WORKER'
                LEFT JOIN matching_origins o ON o.worker_id=p.id
                LEFT JOIN worker_wallets w ON w.worker_profile_id=p.id
                LEFT JOIN quotations q ON q.service_request_id=s.id AND q.worker_profile_id=p.id AND q.status='SUBMITTED'
                JOIN LATERAL (
                  SELECT COUNT(v.rating) reviews,AVG(v.rating) stars,
                   COUNT(IF(b.status='COMPLETED',1,NULL)) finished,
                   COUNT(IF(r.service_category_id=s.service_category_id AND v.rating>=4
                     AND FIND_IN_SET('WORKMANSHIP',v.tags)>0,1,NULL)) workmanship,
                   COUNT(IF(b.status='COMPLETED' AND r.service_category_id=s.service_category_id,1,NULL)) relevant,
                   COUNT(IF(b.status='CANCELLED' AND b.closure_reason IN ('WORKER_CANCELLED','WORKER_NO_SHOW'),1,NULL)) failures,
                   COUNT(IF(b.status IN (:blocking),1,NULL)) workload,
                   COUNT(IF(b.status IN (:blocking) AND s.schedule_type='SPECIFIC' AND b.starts_at<DATE_ADD(:requested,INTERVAL COALESCE(q.duration_minutes,15)+15 MINUTE)
                      AND b.ends_at>DATE_SUB(:requested,INTERVAL 15 MINUTE),1,NULL)) conflicts
                  FROM bookings b JOIN service_requests r ON r.id=b.service_request_id
                  LEFT JOIN booking_reviews v ON v.booking_id=b.id AND v.hidden=0
                  WHERE b.worker_profile_id=p.id
                ) h ON TRUE
                WHERE s.id=:request AND s.status='OPEN' AND p.verification_status='APPROVED' AND p.availability='AVAILABLE'
                AND EXISTS(SELECT 1 FROM worker_service_areas z WHERE z.worker_profile_id=p.id AND z.province_code=s.province_code
                AND (z.ward_code='' OR z.ward_code=s.ward_code))
                AND h.conflicts=0 AND (:quotes=0 OR q.id IS NOT NULL)
                """)
            .param("request", request.getId())
            .param("quotes", quotes ? 1 : 0)
            .param("now", DatabaseUtc.write(now))
            .param("requested", DatabaseUtc.write(request.deadline()))
            .param("blocking", BookingStatus.BLOCKING_SCHEDULE.stream().map(Enum::name).toList())
            .query((r, i) -> {
              Long quote = r.getObject("quote", Long.class);
              if (quote != null && blocked.contains(quote)) return null;

              long commission =
                  FinancePolicy.commission(
                      quote == null ? QuotationForm.MIN_LABOR : r.getLong("labor_cost"),
                      finance.commissionRateBps());
              if (r.getObject("id") != null) {
                var standing =
                    Standing.of(WalletStore.map(r, i), finance, r.getLong("overdue"), null);
                if (!standing.blockersFor(commission).isEmpty()) return null;
              } else if (commission > finance.debtLimit()) return null;
              Integer km = null;
              if (address.getLatitude() != null
                  && address.getLongitude() != null
                  && r.getObject("latitude") != null) {
                double distance =
                    MatchingModel.haversine(
                        r.getDouble("latitude"),
                        r.getDouble("longitude"),
                        address.getLatitude(),
                        address.getLongitude());
                km = (int) Math.round(distance);
              }
              return new Evidence(
                      r.getLong("profile"),
                      r.getString("full_name"),
                      request.getCategory().getName(),
                      quote,
                      r.getObject("revision", Integer.class),
                      km,
                      r.getObject("stars", Double.class),
                      r.getInt("reviews"),
                      r.getInt("relevant"),
                      r.getInt("workmanship"),
                      r.getInt("finished"),
                      r.getInt("failures"),
                      r.getInt("workload"),
                      r.getBoolean("different_time"))
                  .score(policy);
            })
            .stream()) {
      ranked = MatchingModel.rank(rows.filter(Objects::nonNull), quotes ? 0 : policy.topN());
    }
    var top =
        ranked.stream().filter(m -> m.score() >= policy.minimum()).limit(policy.topN()).toList();
    store.log(request.getId(), version, quotes ? "QUOTES" : "WORKERS", top);
    return new Ranking(ranked, top);
  }
}
