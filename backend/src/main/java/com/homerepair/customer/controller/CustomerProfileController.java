package com.homerepair.customer.controller;

import com.homerepair.auth.dto.UserResponse;
import com.homerepair.auth.service.RefreshTokenCookieService;
import com.homerepair.customer.dto.ProfileUpdate;
import com.homerepair.customer.service.CustomerProfileService;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.dto.PasswordChange;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.AccountPasswordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/customer")
@SecurityRequirement(name = "bearerAuth")
public class CustomerProfileController {
  private final CustomerProfileService profiles;
  private final RefreshTokenCookieService cookies;
  private final AccountPasswordService passwords;

  public CustomerProfileController(
      CustomerProfileService profiles,
      RefreshTokenCookieService cookies,
      AccountPasswordService passwords) {
    this.profiles = profiles;
    this.cookies = cookies;
    this.passwords = passwords;
  }

  @GetMapping("/profile")
  public UserResponse profile(@AuthenticationPrincipal AuthenticatedUser principal) {
    return profiles.get(principal);
  }

  @PatchMapping("/profile")
  public UserResponse updateProfile(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody ProfileUpdate request) {
    return profiles.update(principal, request);
  }

  @GetMapping(value = "/profile/photo", produces = MediaType.IMAGE_PNG_VALUE)
  public ResponseEntity<byte[]> readPhoto(@AuthenticationPrincipal AuthenticatedUser principal) {
    return ResponseEntity.ok()
        .contentType(MediaType.IMAGE_PNG)
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(profiles.readPhoto(principal));
  }

  @PutMapping(value = "/profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public UserResponse uploadPhoto(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestPart("photo") MultipartFile photo) {
    return profiles.uploadPhoto(principal, photo);
  }

  @DeleteMapping("/profile/photo")
  public UserResponse removePhoto(@AuthenticationPrincipal AuthenticatedUser principal) {
    return profiles.removePhoto(principal);
  }

  @PutMapping("/settings/password")
  @Operation(summary = "Change the customer password and invalidate all existing sessions")
  public ResponseEntity<Void> changePassword(
      @AuthenticationPrincipal AuthenticatedUser principal, @RequestBody PasswordChange request) {
    passwords.change(principal, Role.CUSTOMER, request);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
        .build();
  }
}
