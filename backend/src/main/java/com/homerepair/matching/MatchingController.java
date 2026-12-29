package com.homerepair.matching;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.matching.MatchingModel.*;
import com.homerepair.quotation.service.WorkerEligibility;
import com.homerepair.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class MatchingController {
  private final AdminAccess access;
  private final MatchingStore store;
  private final MatchingService service;
  private final WorkerEligibility workers;
  private final JdbcClient db;

  @GetMapping("/customer/service-requests/{id}/recommendations")
  public List<Match> recommendations(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable Long id) {
    return service.recommendations(p, id);
  }

  @GetMapping("/admin/matching")
  public MatchingStore.Dashboard dashboard(@AuthenticationPrincipal AuthenticatedUser p) {
    access.require(p);
    return store.dashboard();
  }

  record Change(
      @Positive int version,
      @Valid @NotNull Policy settings,
      @NotBlank @Size(min = 10, max = 500) String reason) {}

  @PutMapping("/admin/matching")
  public void change(
      @AuthenticationPrincipal AuthenticatedUser p, @Valid @RequestBody Change body) {
    store.update(access.require(p).getId(), body.version(), body.settings(), body.reason());
  }

  record Origin(
      @NotNull @Min(-90) @Max(90) Double latitude,
      @NotNull @Min(-180) @Max(180) Double longitude) {}

  @GetMapping("/worker/matching-origin")
  @Transactional(readOnly = true)
  public boolean origin(@AuthenticationPrincipal AuthenticatedUser p) {
    return db.sql("SELECT EXISTS(SELECT 1 FROM matching_origins WHERE worker_id=?)")
        .param(workers.signedIn(p).profileId())
        .query(Boolean.class)
        .single();
  }

  @PutMapping("/worker/matching-origin")
  @Transactional
  public void save(@AuthenticationPrincipal AuthenticatedUser p, @Valid @RequestBody Origin body) {
    db.sql(
            "INSERT INTO matching_origins VALUES (?,?,?) ON DUPLICATE KEY UPDATE latitude=?,longitude=?")
        .params(
            workers.signedIn(p).profileId(),
            body.latitude(),
            body.longitude(),
            body.latitude(),
            body.longitude())
        .update();
  }

  @DeleteMapping("/worker/matching-origin")
  @Transactional
  public void remove(@AuthenticationPrincipal AuthenticatedUser p) {
    db.sql("DELETE FROM matching_origins WHERE worker_id=?")
        .param(workers.signedIn(p).profileId())
        .update();
  }
}
