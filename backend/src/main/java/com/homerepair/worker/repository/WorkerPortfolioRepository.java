package com.homerepair.worker.repository;

import com.homerepair.worker.entity.WorkerPortfolioItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkerPortfolioRepository extends JpaRepository<WorkerPortfolioItem, Long> {
  List<WorkerPortfolioItem> findByProfileIdOrderByIdDesc(Long profileId);

  Optional<WorkerPortfolioItem> findByIdAndProfileId(Long id, Long profileId);

  long countByProfileId(Long profileId);
}
