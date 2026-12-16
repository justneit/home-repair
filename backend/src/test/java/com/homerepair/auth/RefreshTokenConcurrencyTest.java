package com.homerepair.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.auth.service.RefreshTokenService;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.support.AbstractIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RefreshTokenConcurrencyTest extends AbstractIntegrationTest {

  private static final int THREADS = 4;

  @Autowired private RefreshTokenService refreshTokenService;

  @Test
  void onlyOneConcurrentRefreshOfTheSameTokenSucceeds() throws Exception {
    register("race@example.com", "0901234567", "CUSTOMER");
    String token = refreshCookieValue(login("race@example.com", PASSWORD));

    CyclicBarrier barrier = new CyclicBarrier(THREADS);
    List<Future<Object>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
      for (int i = 0; i < THREADS; i++) {
        futures.add(
            executor.submit(() -> {
              barrier.await();
              try {
                return refreshTokenService.rotate(token);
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
        .filteredOn(RefreshTokenService.IssuedRefreshToken.class::isInstance)
        .hasSize(1);
    assertThat(outcomes)
        .filteredOn(ErrorCode.class::isInstance)
        .hasSize(THREADS - 1)
        .containsOnly(ErrorCode.REFRESH_TOKEN_REVOKED);
    // The winner's new token is still the single active token of the session.
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE revoked_at IS NULL", Integer.class))
        .isEqualTo(1);
  }
}
