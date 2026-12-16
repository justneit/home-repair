package com.homerepair.worker.repository;

import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.enums.VerificationStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkerProfileRepository extends JpaRepository<WorkerProfile, Long> {

  Optional<WorkerProfile> findByUserId(Long userId);

  /**
   * Locks the profile row ({@code SELECT ... FOR UPDATE}). Every verification status change takes
   * this lock first, so concurrent submissions and admin decisions are serialized and cannot both
   * succeed from the same starting status.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from WorkerProfile p where p.user.id = :userId")
  Optional<WorkerProfile> findByUserIdForUpdate(@Param("userId") Long userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from WorkerProfile p where p.id = :id")
  Optional<WorkerProfile> findByIdForUpdate(@Param("id") Long id);

  /** Current status straight from the database (never from a token). */
  @Query("select p.verificationStatus from WorkerProfile p where p.user.id = :userId")
  Optional<VerificationStatus> findStatusByUserId(@Param("userId") Long userId);
}
