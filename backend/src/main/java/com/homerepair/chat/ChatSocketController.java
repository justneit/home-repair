package com.homerepair.chat;

import com.homerepair.common.exception.ApiException;
import com.homerepair.realtime.RealtimePrincipal;
import java.security.Principal;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

@Controller
class ChatSocketController {
  private final ChatService chat;

  ChatSocketController(ChatService chat) {
    this.chat = chat;
  }

  record TextCommand(long conversationId, long quotationId, UUID clientId, String body) {}

  record Acknowledgement(UUID clientId, Long messageId, String error) {}

  @SubscribeMapping("/ready")
  String ready() {
    return "ready";
  }

  @MessageMapping("/chat.send")
  @SendToUser(value = "/queue/chat-acks", broadcast = false)
  Acknowledgement send(TextCommand command, Principal principal) {
    if (!(principal instanceof RealtimePrincipal authenticated) || command.clientId() == null) {
      return new Acknowledgement(command.clientId(), null, "VALIDATION_ERROR");
    }
    try {
      var message =
          chat.send(
              authenticated.user(),
              command.conversationId(),
              command.quotationId(),
              command.clientId(),
              command.body(),
              null);
      return new Acknowledgement(command.clientId(), message.id(), null);
    } catch (ApiException ex) {
      return new Acknowledgement(command.clientId(), null, ex.getErrorCode().name());
    }
  }
}
