package com.homerepair.worker;

import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import com.homerepair.worker.service.WorkerVerificationReviewService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class VerificationDecisionConcurrencyTest extends AbstractIntegrationTest {

  private static final int THREADS = 4;

  @Autowired private UserService userService;
  @Autowired private WorkerVerificationReviewService reviewService;

  @Test
  void concurrentConflictingDecisionsResultInExactlyOne() throws Exception {
    long categoryId =
        jdbc.queryForObject(
            "SELECT id FROM service_categories WHERE name = 'Sửa khóa'", Long.class);
    assertThat(
            mvc.post()
                .uri("/api/v1/auth/register/worker")
                .multipart()
                .file(
                    jsonPart(
                        "data",
                        withEmailVerification(
                            registrationJson("race@example.com", "0912345678", categoryId))))
                .file(png("profilePhoto"))
                .file(png("idCardFront"))
                .file(png("idCardBack"))
                .file(jpeg("portrait"))
                .header(HttpHeaders.ORIGIN, TRUSTED_ORIGIN)
                .exchange())
        .hasStatus(HttpStatus.CREATED);
    long applicationId =
        jdbc.queryForObject("SELECT current_application_id FROM worker_profiles", Long.class);
    User first =
        userService.createUser("Admin A", "a@example.com", "0900000001", PASSWORD, Role.ADMIN);
    User second =
        userService.createUser("Admin B", "b@example.com", "0900000002", PASSWORD, Role.ADMIN);

    CyclicBarrier barrier = new CyclicBarrier(THREADS);
    List<Future<Object>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
      for (int i = 0; i < THREADS; i++) {
        boolean approve = i % 2 == 0;
        Long adminId = approve ? first.getId() : second.getId();
        futures.add(
            executor.submit(() -> {
              barrier.await();
              try {
                return approve
                    ? reviewService.approve(applicationId, adminId, null)
                    : reviewService.reject(applicationId, adminId, "Giấy tờ không hợp lệ");
              } catch (ApiException ex) {
                return ex.getErrorCode();
              }
            }));
      }
    }

    List<Object> outcomes = new ArrayList<>();
    for (Future<Object> future : futures) {
      outcomes.add(future.get());
    }
    assertThat(outcomes)
        .filteredOn(ErrorCode.class::isInstance)
        .hasSize(THREADS - 1)
        .containsOnly(ErrorCode.VERIFICATION_STATUS_CONFLICT);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM worker_verification_events WHERE action <> 'SUBMITTED'",
                Integer.class))
        .isEqualTo(1);
    String profileStatus =
        jdbc.queryForObject("SELECT verification_status FROM worker_profiles", String.class);
    String applicationStatus =
        jdbc.queryForObject(
            "SELECT status FROM worker_verification_applications WHERE id = ?",
            String.class,
            applicationId);
    assertThat(profileStatus).isIn("APPROVED", "REJECTED").isEqualTo(applicationStatus);
  }
}
