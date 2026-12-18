package com.homerepair.quotation.repository;

import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.ScheduleType;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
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
  @EntityGraph(attributePaths = "category")
  @Query(
      value =
          """
          select r from ServiceRequest r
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
          """,
      countQuery =
          """
          select count(r) from ServiceRequest r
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
          """)
  Page<ServiceRequest> discover(
      Long workerId,
      Collection<Long> categoryIds,
      Long categoryId,
      ScheduleType scheduleType,
      String provinceCode,
      String pattern,
      String quoted,
      Pageable pageable);
}
