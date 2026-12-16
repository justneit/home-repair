package com.homerepair.servicerequest.repository;

import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

  @EntityGraph(attributePaths = "category")
  Optional<ServiceRequest> findByIdAndCustomerId(Long id, Long customerId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ServiceRequest r where r.id = :id and r.customer.id = :customerId")
  Optional<ServiceRequest> findByIdAndCustomerIdForUpdate(Long id, Long customerId);

  /** Locks the request row (the booking module takes it before the booking row). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ServiceRequest r where r.id = :id")
  Optional<ServiceRequest> findByIdForUpdate(Long id);

  Optional<ServiceRequest> findByCustomerIdAndClientRequestId(
      Long customerId, String clientRequestId);

  /**
   * The customer's requests, newest first. {@code pattern} is a LIKE pattern (with {@code \}
   * escapes) matched against title and description; the column collation makes it case- and
   * accent-insensitive.
   */
  @EntityGraph(attributePaths = "category")
  @Query(
      value =
          """
          select r from ServiceRequest r
          where r.customer.id = :customerId
            and (:anyStatus = true or r.status in :statuses)
            and (:pattern is null
                 or r.title like :pattern escape '\\'
                 or r.description like :pattern escape '\\')
          """,
      countQuery =
          """
          select count(r) from ServiceRequest r
          where r.customer.id = :customerId
            and (:anyStatus = true or r.status in :statuses)
            and (:pattern is null
                 or r.title like :pattern escape '\\'
                 or r.description like :pattern escape '\\')
          """)
  Page<ServiceRequest> search(
      Long customerId,
      boolean anyStatus,
      Collection<ServiceRequestStatus> statuses,
      String pattern,
      Pageable pageable);
}
