package com.homerepair.worker.repository;

import com.homerepair.worker.entity.WorkerVerificationEvent;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkerVerificationEventRepository
    extends JpaRepository<WorkerVerificationEvent, Long> {

  @EntityGraph(attributePaths = {"actor", "application"})
  List<WorkerVerificationEvent> findByProfileIdOrderByCreatedAtAscIdAsc(Long profileId);
}
