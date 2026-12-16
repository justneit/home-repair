package com.homerepair.worker.repository;

import com.homerepair.worker.entity.WorkerVerificationDocument;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkerVerificationDocumentRepository
    extends JpaRepository<WorkerVerificationDocument, Long> {

  /** Loads the document with its owner, for access checks. */
  @Query(
      """
      select d from WorkerVerificationDocument d
      join fetch d.application a
      join fetch a.profile p
      join fetch p.user
      where d.id = :id
      """)
  Optional<WorkerVerificationDocument> findWithOwnerById(@Param("id") Long id);
}
