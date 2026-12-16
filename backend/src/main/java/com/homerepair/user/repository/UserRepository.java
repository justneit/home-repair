package com.homerepair.user.repository;

import com.homerepair.user.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from User u where u.id = :id")
  Optional<User> findByIdForUpdate(Long id);

  @Query("select u.sessionVersion from User u where u.id = :id")
  Optional<Long> findSessionVersion(Long id);

  boolean existsByPhoneNumberAndIdNot(String phoneNumber, Long id);

  /** Expects a normalized (lower-cased) email. */
  Optional<User> findByEmail(String email);

  boolean existsByEmail(String email);

  Optional<User> findByGoogleSubject(String googleSubject);

  /** Expects a normalized phone number. */
  boolean existsByPhoneNumber(String phoneNumber);
}
