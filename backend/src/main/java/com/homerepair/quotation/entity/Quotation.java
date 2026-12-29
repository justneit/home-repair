package com.homerepair.quotation.entity;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.quotation.enums.QuotationAction;
import com.homerepair.quotation.enums.QuotationClosedReason;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.user.entity.User;
import com.homerepair.worker.entity.WorkerProfile;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A worker's estimate for a service request. Amounts are whole VND. The commission and the worker's
 * proceeds are estimates frozen with the rate in effect when the quotation was last changed;
 * nothing is deducted or collected.
 *
 * <p>Callers lock the request row before changing a quotation, so status changes of all quotations
 * of one request are serialized.
 */
@Entity
@Table(name = "quotations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Quotation {

  /** What the worker proposes. {@code inspectionFee} applies only if the customer declines. */
  public record Terms(
      long laborCost,
      long materialCost,
      Long inspectionFee,
      String approach,
      LocalDate appointmentDate,
      LocalTime appointmentTime,
      int durationMinutes,
      String notes) {}

  /** Derived amounts. Commission applies to labor only, never to materials. */
  public record Pricing(long estimatedTotal, long commissionAmount, long workerProceeds) {
    public static Pricing of(long laborCost, long materialCost, int commissionRateBps) {
      long commission =
          BigDecimal.valueOf(laborCost)
              .multiply(BigDecimal.valueOf(commissionRateBps))
              .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP)
              .longValueExact();
      long total = laborCost + materialCost;
      return new Pricing(total, commission, total - commission);
    }
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "service_request_id", nullable = false, updatable = false)
  private ServiceRequest request;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "worker_profile_id", nullable = false, updatable = false)
  private WorkerProfile worker;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 20)
  private QuotationStatus status;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "closed_reason", length = 30)
  private QuotationClosedReason closedReason;

  /** Starts at 1 and increases with every edit; customers accept a specific revision. */
  @Column(name = "revision", nullable = false)
  private int revision;

  @Column(name = "labor_cost", nullable = false)
  private long laborCost;

  @Column(name = "material_cost", nullable = false)
  private long materialCost;

  @Column(name = "inspection_fee")
  private Long inspectionFee;

  @Column(name = "estimated_total", nullable = false)
  private long estimatedTotal;

  @Column(name = "commission_rate_bps", nullable = false)
  private int commissionRateBps;

  @Column(name = "commission_amount", nullable = false)
  private long commissionAmount;

  @Column(name = "worker_proceeds", nullable = false)
  private long workerProceeds;

  @Column(name = "approach", nullable = false, length = 2000)
  private String approach;

  @Column(name = "appointment_date", nullable = false)
  private LocalDate appointmentDate;

  @Column(name = "appointment_time", nullable = false)
  private LocalTime appointmentTime;

  @Column(name = "duration_minutes", nullable = false)
  private int durationMinutes;

  @Column(name = "notes", length = 1000)
  private String notes;

  @Column(name = "withdrawal_reason", length = 500)
  private String withdrawalReason;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private Instant submittedAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "withdrawn_at")
  private Instant withdrawnAt;

  @Column(name = "accepted_at")
  private Instant acceptedAt;

  @Column(name = "closed_at")
  private Instant closedAt;

  @Getter(AccessLevel.NONE)
  @OneToMany(mappedBy = "quotation", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  private List<QuotationEvent> events = new ArrayList<>();

  public static Quotation submit(
      ServiceRequest request,
      WorkerProfile worker,
      Terms terms,
      int commissionRateBps,
      User actor,
      Instant now) {
    Quotation quotation = new Quotation();
    quotation.request = request;
    quotation.worker = worker;
    quotation.status = QuotationStatus.SUBMITTED;
    quotation.revision = 1;
    quotation.apply(terms, commissionRateBps);
    quotation.submittedAt = now;
    quotation.updatedAt = now;
    quotation.record(QuotationAction.SUBMITTED, null, null, actor, now);
    return quotation;
  }

  public void revise(Terms terms, int commissionRateBps, User actor, Instant now) {
    requireActive();
    apply(terms, commissionRateBps);
    revision++;
    updatedAt = now;
    record(QuotationAction.UPDATED, status, null, actor, now);
  }

  public void withdraw(String reason, User actor, Instant now) {
    requireActive();
    status = QuotationStatus.WITHDRAWN;
    withdrawalReason = reason;
    withdrawnAt = now;
    updatedAt = now;
    record(QuotationAction.WITHDRAWN, QuotationStatus.SUBMITTED, reason, actor, now);
  }

  public void accept(User actor, Instant now) {
    requireActive();
    status = QuotationStatus.ACCEPTED;
    acceptedAt = now;
    updatedAt = now;
    record(QuotationAction.ACCEPTED, QuotationStatus.SUBMITTED, null, actor, now);
  }

  public void close(QuotationClosedReason reason, User actor, Instant now) {
    requireActive();
    status = QuotationStatus.CLOSED;
    closedReason = reason;
    closedAt = now;
    updatedAt = now;
    record(QuotationAction.CLOSED, QuotationStatus.SUBMITTED, reason.name(), actor, now);
  }

  /**
   * Ends an accepted quotation whose booking was cancelled by the worker, when the customer reopens
   * the request. Prices and terms are not changed; the history keeps the acceptance.
   */
  public void release(User actor, Instant now) {
    if (status != QuotationStatus.ACCEPTED) {
      throw new ApiException(ErrorCode.QUOTATION_STATUS_CONFLICT);
    }
    status = QuotationStatus.CLOSED;
    closedReason = QuotationClosedReason.BOOKING_CANCELLED;
    closedAt = now;
    updatedAt = now;
    record(
        QuotationAction.CLOSED,
        QuotationStatus.ACCEPTED,
        QuotationClosedReason.BOOKING_CANCELLED.name(),
        actor,
        now);
  }

  public boolean expired(Instant now) {
    return com.homerepair.booking.entity.Booking.instantOf(
                getAppointmentDate(), getAppointmentTime())
            .isBefore(now.plus(30, ChronoUnit.MINUTES))
        || !now.isBefore(getUpdatedAt().plus(48, ChronoUnit.HOURS));
  }

  public boolean isActive() {
    return status.isActive();
  }

  public List<QuotationEvent> getEvents() {
    return Collections.unmodifiableList(events);
  }

  private void requireActive() {
    if (!status.isActive()) {
      throw new ApiException(ErrorCode.QUOTATION_STATUS_CONFLICT);
    }
  }

  private void apply(Terms terms, int rateBps) {
    Pricing pricing = Pricing.of(terms.laborCost(), terms.materialCost(), rateBps);
    laborCost = terms.laborCost();
    materialCost = terms.materialCost();
    inspectionFee = terms.inspectionFee();
    approach = terms.approach();
    appointmentDate = terms.appointmentDate();
    appointmentTime = terms.appointmentTime();
    durationMinutes = terms.durationMinutes();
    notes = terms.notes();
    commissionRateBps = rateBps;
    estimatedTotal = pricing.estimatedTotal();
    commissionAmount = pricing.commissionAmount();
    workerProceeds = pricing.workerProceeds();
  }

  private void record(
      QuotationAction action, QuotationStatus from, String note, User actor, Instant now) {
    events.add(new QuotationEvent(this, action, from, note, actor, now));
  }
}
