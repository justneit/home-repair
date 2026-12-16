package com.homerepair.auth.repository;

import com.homerepair.auth.entity.EmailVerification;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

  /** The most recently sent code for an email, locked so attempts are counted exactly. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select v from EmailVerification v where v.email = :email"
          + " order by v.createdAt desc, v.id desc limit 1")
  Optional<EmailVerification> findLatestForUpdate(@Param("email") String email);

  Optional<EmailVerification> findFirstByEmailOrderByCreatedAtDescIdDesc(String email);

  long countByEmailAndCreatedAtAfter(String email, Instant since);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select v from EmailVerification v where v.tokenHash = :tokenHash")
  Optional<EmailVerification> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);
}
