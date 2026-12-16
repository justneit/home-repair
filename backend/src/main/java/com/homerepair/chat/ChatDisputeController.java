package com.homerepair.chat;

import com.homerepair.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/chat/disputes")
class ChatDisputeController {
  private final ChatDisputeService disputes;

  ChatDisputeController(ChatDisputeService disputes) {
    this.disputes = disputes;
  }

  record Resolution(String note) {}

  @GetMapping
  ChatDisputeService.Disputes list(
      @AuthenticationPrincipal AuthenticatedUser admin,
      @RequestParam(defaultValue = "0") long before) {
    return disputes.list(admin, before);
  }

  @GetMapping("/{booking}/messages")
  ChatDisputeService.Evidence history(
      @AuthenticationPrincipal AuthenticatedUser admin,
      @PathVariable long booking,
      @RequestParam(defaultValue = "0") long before) {
    return disputes.history(admin, booking, before);
  }

  @GetMapping("/{booking}/messages/{message}/image")
  ResponseEntity<byte[]> image(
      @AuthenticationPrincipal AuthenticatedUser admin,
      @PathVariable long booking,
      @PathVariable long message) {
    return ChatController.imageResponse(disputes.image(admin, booking, message));
  }

  @PutMapping("/{booking}/resolution")
  ResponseEntity<Void> resolve(
      @AuthenticationPrincipal AuthenticatedUser admin,
      @PathVariable long booking,
      @RequestBody Resolution resolution) {
    disputes.resolve(admin, booking, resolution.note());
    return ResponseEntity.noContent().build();
  }
}
