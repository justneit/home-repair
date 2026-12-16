package com.homerepair.chat;

import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/chat")
@Tag(name = "Tin nhắn dịch vụ")
class ChatController {
  private final ChatService chat;
  private final ChatRetention retention;

  ChatController(ChatService chat, ChatRetention retention) {
    this.chat = chat;
    this.retention = retention;
  }

  record Policy(long graceSeconds, long historySeconds, long purgeSeconds) {}

  @GetMapping("/retention")
  Policy retention() {
    return new Policy(
        retention.grace().toSeconds(),
        retention.history().toSeconds(),
        retention.purge().toSeconds());
  }

  @GetMapping("/conversations")
  ChatService.Page<ChatService.ConversationView> list(
      @AuthenticationPrincipal AuthenticatedUser user,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") long after) {
    return chat.list(user, q, after);
  }

  @GetMapping("/requests/{id}/conversations")
  java.util.List<ChatService.ConversationView> forRequest(
      @AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
    return chat.forRequest(user, id);
  }

  @GetMapping("/unread")
  ChatService.Counts unread(@AuthenticationPrincipal AuthenticatedUser user) {
    return chat.count(user);
  }

  @GetMapping("/conversations/{id}/messages")
  ChatService.History history(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestParam(defaultValue = "0") long before) {
    return chat.history(user, id, before);
  }

  @PostMapping(
      path = "/conversations/{id}/messages",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ChatStore.Message send(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestParam long quotationId,
      @RequestParam UUID clientId,
      @RequestParam(required = false) String body,
      @RequestPart(required = false) MultipartFile image) {
    return chat.send(user, id, quotationId, clientId, body, image);
  }

  @PutMapping("/conversations/{id}/read")
  ResponseEntity<Void> read(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @RequestParam long through) {
    chat.read(user, id, through);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/conversations/{id}/messages/{messageId}/image")
  ResponseEntity<byte[]> image(
      @AuthenticationPrincipal AuthenticatedUser user,
      @PathVariable long id,
      @PathVariable long messageId) {
    return imageResponse(chat.image(user, id, messageId));
  }

  static ResponseEntity<byte[]> imageResponse(ChatService.ImageContent image) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(image.contentType()))
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(image.bytes());
  }
}
