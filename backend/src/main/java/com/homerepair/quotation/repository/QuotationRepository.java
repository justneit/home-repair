package com.homerepair.quotation.repository;

import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.enums.QuotationStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface QuotationRepository extends JpaRepository<Quotation, Long> {

  /** The request a worker's quotation belongs to; used to take the request lock first. */
  @Query("select q.request.id from Quotation q where q.id = :id and q.worker.id = :workerId")
  Optional<Long> findRequestId(Long id, Long workerId);

  /** Locking read: always returns the latest committed state. Take the request lock first. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select q from Quotation q where q.id = :id")
  Optional<Quotation> findByIdForUpdate(Long id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select q from Quotation q where q.request.id = :requestId and q.status = :status")
  List<Quotation> findByRequestAndStatusForUpdate(Long requestId, QuotationStatus status);

  @Query(
      """
      select q from Quotation q
      where q.request.id = :requestId and q.worker.id = :workerId
        and q.status = com.homerepair.quotation.enums.QuotationStatus.SUBMITTED
      """)
  Optional<Quotation> findActive(Long requestId, Long workerId);

  List<Quotation> findByRequestIdAndStatus(Long requestId, QuotationStatus status);

  /** The worker's most recent quotation for the request, whatever its status. */
  Optional<Quotation> findFirstByRequestIdAndWorkerIdOrderByIdDesc(Long requestId, Long workerId);

  boolean existsByRequestIdAndWorkerId(Long requestId, Long workerId);

  @EntityGraph(attributePaths = {"request", "request.category"})
  Optional<Quotation> findByIdAndWorkerId(Long id, Long workerId);

  @Query(
      """
      select q from Quotation q
      where q.worker.id = :workerId and q.request.id in :requestIds
        and q.status = com.homerepair.quotation.enums.QuotationStatus.SUBMITTED
      """)
  List<Quotation> findActiveForRequests(Long workerId, Collection<Long> requestIds);

  @EntityGraph(attributePaths = {"request", "request.category"})
  @Query(
      value =
          """
          select q from Quotation q
          where q.worker.id = :workerId and (:status is null or q.status = :status)
          """,
      countQuery =
          """
          select count(q) from Quotation q
          where q.worker.id = :workerId and (:status is null or q.status = :status)
          """)
  Page<Quotation> findForWorker(Long workerId, QuotationStatus status, Pageable pageable);

  @EntityGraph(
      attributePaths = {
        "worker",
        "worker.user",
        "worker.approvedApplication",
        "worker.approvedApplication.documents"
      })
  List<Quotation> findByRequestIdAndStatusIn(Long requestId, Collection<QuotationStatus> statuses);
}
