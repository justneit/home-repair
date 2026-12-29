package com.homerepair.quotation.repository;

import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.ScheduleType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Worker-side reads and locks of service requests. */
public interface JobRepository extends Repository<ServiceRequest, Long> {

  @EntityGraph(attributePaths = "category")
  Optional<ServiceRequest> findById(Long id);

  /**
   * Locks the request row. Every quotation change takes this lock first, so submissions, edits,
   * withdrawals, acceptance and cancellation of one request are serialized.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ServiceRequest r where r.id = :id")
  Optional<ServiceRequest> findByIdForUpdate(Long id);

  /**
   * OPEN requests in an active category of {@code categoryIds} whose ward is covered by one of the
   * worker's structured service areas (an empty ward code covers the whole province). {@code
   * pattern} is a LIKE pattern with {@code \} escapes; {@code quoted} is a {@code QuotedFilter}
   * name.
   */
  String FILTER =
      """
      from ServiceRequest r
      where r.status = com.homerepair.servicerequest.enums.ServiceRequestStatus.OPEN
        and r.customer.status = com.homerepair.user.enums.AccountStatus.ACTIVE
        and r.category.active = true
        and r.category.id in :categoryIds
        and exists (
          select 1 from WorkerProfile p join p.serviceAreas a
          where p.id = :workerId
            and a.provinceCode = r.address.provinceCode
            and (a.wardCode = '' or a.wardCode = r.address.wardCode))
        and (:categoryId is null or r.category.id = :categoryId)
        and (:scheduleType is null or r.scheduleType = :scheduleType)
        and (:provinceCode is null or r.address.provinceCode = :provinceCode)
        and (:pattern is null
             or r.title like :pattern escape '\\'
             or r.description like :pattern escape '\\')
        and (:quoted = 'ALL'
             or (:quoted = 'QUOTED' and exists (
                   select 1 from Quotation q
                   where q.request = r and q.worker.id = :workerId
                     and q.status = com.homerepair.quotation.enums.QuotationStatus.SUBMITTED))
             or (:quoted = 'NOT_QUOTED' and not exists (
                   select 1 from Quotation q
                   where q.request = r and q.worker.id = :workerId
                     and q.status = com.homerepair.quotation.enums.QuotationStatus.SUBMITTED)))
        and (
          (r.scheduleType = ASAP and r.updatedAt > :asapCutoff)
          or (r.scheduleType = FLEXIBLE and r.updatedAt > :flexibleCutoff)
          or (r.scheduleType = TODAY and r.preferredDate >= :today)
          or (r.scheduleType = SPECIFIC and r.preferredDate>=:today and r.id not in :excluded))
      """;

  record Visit(Long id, LocalDate date, LocalTime time) {}

  @Query(
      """
      select r.id,r.preferredDate,r.preferredTime from ServiceRequest r
      where r.status=OPEN and r.scheduleType=SPECIFIC and r.preferredDate in :days
        and r.category.id in :categories and exists(
         select 1 from WorkerProfile p join p.serviceAreas a where p.id=:worker
         and a.provinceCode=r.address.provinceCode and (a.wardCode='' or a.wardCode=r.address.wardCode))
      """)
  List<Visit> visits(Long worker, Collection<Long> categories, Collection<LocalDate> days);

  @Query(
      "select distinct b.request.category.id from Booking b where b.worker.id=:workerId and b.status=COMPLETED")
  Set<Long> experienced(Long workerId);

  @EntityGraph(attributePaths = "category")
  @Query(
      value =
          "select r "
              + FILTER
              + """
              order by case when :recommended=true and r.category.id in :experienced then 0 else 1 end,
              case when :recommended=true and r.scheduleType=SPECIFIC then 0 else 1 end
              """,
      countQuery = "select count(r) " + FILTER)
  Page<ServiceRequest> discover(
      Long workerId,
      Collection<Long> categoryIds,
      Long categoryId,
      ScheduleType scheduleType,
      String provinceCode,
      String pattern,
      String quoted,
      Instant asapCutoff,
      Instant flexibleCutoff,
      LocalDate today,
      Collection<Long> excluded,
      boolean recommended,
      Collection<Long> experienced,
      Pageable pageable);
}
