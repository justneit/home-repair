package com.homerepair.review;

import com.homerepair.realtime.RealtimeIdentity;
import com.homerepair.review.ReviewCommands.*;
import com.homerepair.review.ReviewQueries.*;
import com.homerepair.security.AuthenticatedUser;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
class ReviewController {
  private final RealtimeIdentity identity;
  private final ReviewCommands commands;

  private final ReviewQueries reviews;
  private final Reputation reputation;

  @ModelAttribute
  void verifySession(@AuthenticationPrincipal AuthenticatedUser user) {
    if (user != null) identity.verify(user);
  }

  @GetMapping("/workers")
  List<Reputation.Card> directory(@RequestParam(defaultValue = "0") int page) {
    return reputation.directory(page);
  }

  @GetMapping("/workers/{id}/reputation")
  Reputation.Summary summary(@PathVariable long id) {
    return reputation.summary(id);
  }

  @GetMapping("/workers/{id}/reviews")
  Page published(@PathVariable long id, @ModelAttribute Filter filter) {
    return reviews.list(View.PUBLIC, id, filter);
  }

  @GetMapping("/workers/{id}/reviews/photos/{photo}")
  ResponseEntity<byte[]> photo(@PathVariable long id, @PathVariable long photo) {
    return image(reviews.photo(id, photo, false));
  }

  @GetMapping("/admin/reviews/{id}/photos/{photo}")
  ResponseEntity<byte[]> adminPhoto(@PathVariable long id, @PathVariable long photo) {
    return image(reviews.photo(id, photo, true));
  }

  private ResponseEntity<byte[]> image(byte[] bytes) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.IMAGE_PNG)
        .body(bytes);
  }

  @GetMapping("/customer/bookings/{id}/review")
  BookingReview booking(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
    return reviews.booking(user.id(), id);
  }

  @PostMapping("/customer/bookings/{id}/review")
  void submit(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestPart Draft draft,
      @RequestPart(required = false) List<MultipartFile> photos) {
    commands.save(user.id(), id, draft, photos == null ? List.of() : photos, false);
  }

  @PutMapping("/customer/bookings/{id}/review")
  void edit(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestPart Draft draft,
      @RequestPart(required = false) List<MultipartFile> photos) {
    commands.save(user.id(), id, draft, photos == null ? List.of() : photos, true);
  }

  @GetMapping("/customer/reviews")
  Page history(@AuthenticationPrincipal AuthenticatedUser user, @ModelAttribute Filter filter) {
    return reviews.list(View.CUSTOMER, user.id(), filter);
  }

  @GetMapping("/worker/reviews")
  Page received(@AuthenticationPrincipal AuthenticatedUser user, @ModelAttribute Filter filter) {
    return reviews.list(View.WORKER, user.id(), filter);
  }

  @PostMapping("/worker/reviews/{id}/response")
  void reply(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestBody Reply reply) {
    commands.reply(user.id(), id, reply, "REPLY");
  }

  @PutMapping("/worker/reviews/{id}/response")
  void editReply(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestBody Reply reply) {
    commands.reply(user.id(), id, reply, "EDIT_REPLY");
  }

  @DeleteMapping("/worker/reviews/{id}/response")
  void delete(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestParam int revision) {
    commands.reply(user.id(), id, new Reply(null, revision), "DELETE");
  }

  @PostMapping({"/customer/reviews/{id}/reports", "/worker/reviews/{id}/reports"})
  void report(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestBody Report report) {
    commands.report(user.id(), id, report);
  }

  @GetMapping("/admin/reviews")
  Page all(@ModelAttribute Filter filter) {
    return reviews.list(View.ADMIN, 0, filter);
  }

  @PostMapping("/admin/reviews/{id}/moderation")
  void moderate(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestBody Moderation moderation) {
    commands.moderate(user.id(), id, moderation);
  }
}
