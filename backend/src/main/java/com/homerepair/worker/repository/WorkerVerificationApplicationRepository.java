package com.homerepair.worker.repository;

import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.enums.VerificationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkerVerificationApplicationRepository
    extends JpaRepository<WorkerVerificationApplication, Long> {

  /**
   * Current application of each worker (one row per worker), filtered by status, a search term
   * (name, email or phone; {@code search} must already contain the LIKE wildcards) and category.
   */
  @EntityGraph(attributePaths = {"profile", "profile.user"})
  @Query(
      value =
          """
          select a from WorkerVerificationApplication a
          join a.profile p
          join p.user u
          where (p.currentApplication = a
                 or (:status = com.homerepair.worker.enums.VerificationStatus.APPROVED
                     and p.approvedApplication = a))
            and (a.status <> com.homerepair.worker.enums.VerificationStatus.APPROVED
                 or p.approvedApplication = a)
            and (:status is null or a.status = :status)
            and (:search is null
                 or a.fullName like :search escape '!'
                 or u.fullName like :search escape '!'
                 or u.email like :search escape '!'
                 or u.phoneNumber like :search escape '!')
            and (:categoryId is null or exists (
                 select 1 from WorkerVerificationApplication a2 join a2.categories c
                 where a2 = a and c.id = :categoryId))
          """,
      countQuery =
          """
          select count(a) from WorkerVerificationApplication a
          join a.profile p
          join p.user u
          where (p.currentApplication = a
                 or (:status = com.homerepair.worker.enums.VerificationStatus.APPROVED
                     and p.approvedApplication = a))
            and (a.status <> com.homerepair.worker.enums.VerificationStatus.APPROVED
                 or p.approvedApplication = a)
            and (:status is null or a.status = :status)
            and (:search is null
                 or a.fullName like :search escape '!'
                 or u.fullName like :search escape '!'
                 or u.email like :search escape '!'
                 or u.phoneNumber like :search escape '!')
            and (:categoryId is null or exists (
                 select 1 from WorkerVerificationApplication a2 join a2.categories c
                 where a2 = a and c.id = :categoryId))
          """)
  Page<WorkerVerificationApplication> searchCurrent(
      @Param("status") VerificationStatus status,
      @Param("search") String search,
      @Param("categoryId") Long categoryId,
      Pageable pageable);

  /** Profile id only, without loading the application into the persistence context. */
  @Query("select a.profile.id from WorkerVerificationApplication a where a.id = :id")
  Optional<Long> findProfileIdById(@Param("id") Long id);

  List<WorkerVerificationApplication> findByProfileIdOrderBySubmittedAtDescIdDesc(Long profileId);
}
