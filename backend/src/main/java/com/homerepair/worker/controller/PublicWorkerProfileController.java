package com.homerepair.worker.controller;

import com.homerepair.worker.dto.WorkerProfiles.PublicProfile;
import com.homerepair.worker.service.WorkerProfileManagementService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/workers/{id}")
@Tag(name = "Public worker profiles")
public class PublicWorkerProfileController {
  private final WorkerProfileManagementService profiles;

  public PublicWorkerProfileController(WorkerProfileManagementService profiles) {
    this.profiles = profiles;
  }

  @GetMapping
  public ResponseEntity<PublicProfile> profile(@PathVariable Long id) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(profiles.publicProfile(id));
  }

  @GetMapping("/photo")
  public ResponseEntity<byte[]> photo(@PathVariable Long id) {
    return DocumentResponses.of(profiles.publicProfilePhoto(id));
  }

  @GetMapping("/portfolio/{itemId}/photo")
  public ResponseEntity<byte[]> portfolioPhoto(@PathVariable Long id, @PathVariable Long itemId) {
    return DocumentResponses.of(profiles.publicPortfolioPhoto(id, itemId));
  }
}
