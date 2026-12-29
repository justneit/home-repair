package com.homerepair.booking.repository;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface BookingRepository extends JpaRepository<Booking, Long> {

  record Reservation(long workerId, Instant startsAt, Instant endsAt) {}

  @Query(
      "select b.worker.id,b.startsAt,b.endsAt from Booking b where b.worker.id in :workers and b.status in :statuses")
  List<Reservation> reservations(Collection<Long> workers, Collection<BookingStatus> statuses);

  boolean existsByWorkerIdAndStatusIn(Long workerId, Collection<BookingStatus> statuses);

  boolean existsByWorkerIdAndPaymentStatus(
      Long workerId, com.homerepair.booking.enums.PaymentStatus paymentStatus);

  /** Locking read. Take the request lock first (lock order: request, booking, worker profile). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select b from Booking b where b.id = :id")
  Optional<Booking> findByIdForUpdate(Long id);

  @Query("select b.request.id from Booking b where b.id = :id and b.customer.id = :customerId")
  Optional<Long> findRequestIdForCustomer(Long id, Long customerId);

  @Query("select b.request.id from Booking b where b.id = :id and b.worker.id = :workerId")
  Optional<Long> findRequestIdForWorker(Long id, Long workerId);

  @EntityGraph(attributePaths = {"request", "request.category", "worker", "worker.user"})
  Optional<Booking> findByIdAndCustomerId(Long id, Long customerId);

  @EntityGraph(attributePaths = {"request", "request.category"})
  Optional<Booking> findByIdAndWorkerId(Long id, Long workerId);

  /** All bookings of a request, newest first (earlier ones were cancelled by the worker). */
  @EntityGraph(attributePaths = {"worker", "worker.user"})
  List<Booking> findByRequestIdAndCustomerIdOrderByIdDesc(Long requestId, Long customerId);

  @Query("select b from Booking b where b.request.id in :requestIds order by b.id desc")
  List<Booking> findByRequestIds(Collection<Long> requestIds);

  /** Whether the worker has an appointment in a blocking status overlapping [start, end). */
  @Query(
      """
      select count(b) > 0 from Booking b
      where b.worker.id = :workerId and b.status in :statuses
        and b.startsAt < :end and b.endsAt > :start
        and (:excludeId is null or b.id <> :excludeId)
      """)
  boolean existsOverlapping(
      Long workerId,
      Collection<BookingStatus> statuses,
      Instant start,
      Instant end,
      Long excludeId);

  /**
   * The worker's bookings in the given statuses, optionally within [from, to) and matching {@code
   * pattern} (LIKE with {@code \} escapes) on the request title or the customer contact name.
   */
  @EntityGraph(attributePaths = {"request", "request.category"})
  @Query(
      value =
          """
          select b from Booking b join b.request r
          where b.worker.id = :workerId and b.status in :statuses
            and (:from is null or b.startsAt >= :from)
            and (:to is null or b.startsAt < :to)
            and (:pattern is null
                 or r.title like :pattern escape '\\'
                 or b.address.contactName like :pattern escape '\\')
          """,
      countQuery =
          """
          select count(b) from Booking b join b.request r
          where b.worker.id = :workerId and b.status in :statuses
            and (:from is null or b.startsAt >= :from)
            and (:to is null or b.startsAt < :to)
            and (:pattern is null
                 or r.title like :pattern escape '\\'
                 or b.address.contactName like :pattern escape '\\')
          """)
  Page<Booking> search(
      Long workerId,
      Collection<BookingStatus> statuses,
      Instant from,
      Instant to,
      String pattern,
      Pageable pageable);

  @Query("select b.status, count(b) from Booking b where b.worker.id = :workerId group by b.status")
  List<Object[]> countByStatus(Long workerId);

  /** Bookings created by the SQL backfill (their creation event has the SYSTEM actor). */
  @Query(
      "select b from Booking b where exists (select 1 from BookingEvent e"
          + " where e.booking = b and e.action = com.homerepair.booking.enums.BookingAction.CREATED"
          + " and e.actorRole = com.homerepair.booking.enums.ActorRole.SYSTEM)")
  List<Booking> findBackfilled();
}
