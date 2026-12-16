package com.homerepair.worker.controller;

import com.homerepair.auth.service.RefreshTokenCookieService;
import com.homerepair.customer.service.VietnameseLocations;
import com.homerepair.customer.service.VietnameseLocations.Location;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.dto.PasswordChange;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.AccountPasswordService;
import com.homerepair.worker.dto.WorkerProfiles.AreasUpdate;
import com.homerepair.worker.dto.WorkerProfiles.AvailabilityUpdate;
import com.homerepair.worker.dto.WorkerProfiles.ContactUpdate;
import com.homerepair.worker.dto.WorkerProfiles.IntroductionUpdate;
import com.homerepair.worker.dto.WorkerProfiles.PortfolioItem;
import com.homerepair.worker.dto.WorkerProfiles.PortfolioUpdate;
import com.homerepair.worker.dto.WorkerProfiles.PrivateProfile;
import com.homerepair.worker.service.WorkerProfileManagementService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/worker/profile/manage")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Worker profile management")
public class WorkerProfileManagementController {
  private final WorkerProfileManagementService profiles;
  private final VietnameseLocations locations;
  private final AccountPasswordService passwords;
  private final RefreshTokenCookieService cookies;

  public WorkerProfileManagementController(
      WorkerProfileManagementService profiles,
      VietnameseLocations locations,
      AccountPasswordService passwords,
      RefreshTokenCookieService cookies) {
    this.profiles = profiles;
    this.locations = locations;
    this.passwords = passwords;
    this.cookies = cookies;
  }

  @GetMapping
  public PrivateProfile mine(@AuthenticationPrincipal AuthenticatedUser principal) {
    return profiles.mine(principal);
  }

  @PutMapping("/contact")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void contact(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody ContactUpdate update) {
    profiles.updateContact(principal, update);
  }

  @PutMapping("/introduction")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void introduction(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody IntroductionUpdate update) {
    profiles.updateIntroduction(principal, update);
  }

  @PutMapping("/service-areas")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void areas(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody AreasUpdate update) {
    profiles.updateAreas(principal, update);
  }

  @PutMapping("/availability")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void availability(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody AvailabilityUpdate update) {
    profiles.updateAvailability(principal, update);
  }

  @GetMapping("/locations/provinces")
  public List<Location> provinces() {
    return locations.provinces();
  }

  @GetMapping("/locations/provinces/{provinceCode}/wards")
  public List<Location> wards(@PathVariable String provinceCode) {
    return locations.wards(provinceCode);
  }

  @PostMapping(value = "/portfolio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public PortfolioItem addPortfolio(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestPart("data") PortfolioUpdate update,
      @RequestPart("photo") MultipartFile photo) {
    return profiles.addPortfolio(principal, update, photo);
  }

  @PutMapping("/portfolio/{id}")
  public PortfolioItem updatePortfolio(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody PortfolioUpdate update) {
    return profiles.updatePortfolio(principal, id, update);
  }

  @DeleteMapping("/portfolio/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deletePortfolio(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    profiles.deletePortfolio(principal, id);
  }

  @GetMapping("/portfolio/{id}/photo")
  public ResponseEntity<byte[]> portfolioPhoto(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return DocumentResponses.of(profiles.myPortfolioPhoto(principal, id));
  }

  @PutMapping("/password")
  public ResponseEntity<Void> changePassword(
      @AuthenticationPrincipal AuthenticatedUser principal, @RequestBody PasswordChange request) {
    passwords.change(principal, Role.WORKER, request);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
        .build();
  }
}
