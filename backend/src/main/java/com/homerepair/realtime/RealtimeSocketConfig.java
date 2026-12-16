package com.homerepair.realtime;

import com.homerepair.common.exception.ApiException;
import com.homerepair.security.jwt.JwtService;
import com.homerepair.security.jwt.JwtService.AccessSession;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

@Configuration
@EnableScheduling
@EnableWebSocketMessageBroker
class RealtimeSocketConfig implements WebSocketMessageBrokerConfigurer {

  private final JwtService jwt;
  private final RealtimeIdentity identity;
  private final List<String> origins;
  private final Clock clock;
  private final ObjectProvider<ThreadPoolTaskScheduler> heartbeat;
  private final Map<String, WebSocketSession> sockets = new ConcurrentHashMap<>();
  private final Map<String, AccessSession> authenticated = new ConcurrentHashMap<>();

  @Bean
  static ThreadPoolTaskScheduler realtimeHeartbeat() {
    var scheduler = new ThreadPoolTaskScheduler();
    scheduler.setThreadNamePrefix("realtime-heartbeat-");
    return scheduler;
  }

  RealtimeSocketConfig(
      JwtService jwt,
      RealtimeIdentity identity,
      Clock clock,
      @Qualifier("realtimeHeartbeat") ObjectProvider<ThreadPoolTaskScheduler> heartbeat,
      @Value("${app.cors.allowed-origins}") List<String> origins) {
    this.jwt = jwt;
    this.clock = clock;
    this.heartbeat = heartbeat;
    this.identity = identity;
    this.origins = origins;
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    registry.setPreserveReceiveOrder(true);
    registry.addEndpoint("/api/v1/realtime").setAllowedOrigins(origins.toArray(String[]::new));
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.setApplicationDestinationPrefixes("/app");
    registry
        .enableSimpleBroker("/queue")
        .setHeartbeatValue(new long[] {10000, 10000})
        .setTaskScheduler(heartbeat.getObject());
  }

  @Override
  public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
    registry.addDecoratorFactory(handler ->
        new WebSocketHandlerDecorator(handler) {
          @Override
          public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            sockets.put(session.getId(), session);
            super.afterConnectionEstablished(session);
          }

          @Override
          public void afterConnectionClosed(WebSocketSession session, CloseStatus status)
              throws Exception {
            sockets.remove(session.getId());
            authenticated.remove(session.getId());
            super.afterConnectionClosed(session, status);
          }
        });
    registry
        .setMessageSizeLimit(8192)
        .setSendBufferSizeLimit(65536)
        .setSendTimeLimit(10000)
        .setTimeToFirstMessage(10000);
  }

  @Override
  public void configureClientOutboundChannel(ChannelRegistration registration) {
    registration.interceptors(
        new ChannelInterceptor() {
          @Override
          public Message<?> preSend(Message<?> message, MessageChannel channel) {
            if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders())
                    == SimpMessageType.MESSAGE
                && !current(SimpMessageHeaderAccessor.getSessionId(message.getHeaders())))
              return null;
            return message;
          }
        });
  }

  @Scheduled(fixedDelay = 5000)
  void closeExpiredConnections() {
    authenticated
        .keySet()
        .forEach(id -> {
          if (current(id)) return;
          var socket = sockets.get(id);
          if (socket == null) return;
          try {
            socket.close(CloseStatus.POLICY_VIOLATION.withReason("Phiên đã hết hạn"));
          } catch (IOException ex) {
            // Retry the close on the next sweep. Outbound change signals are already blocked.
          }
        });
  }

  private boolean current(String id) {
    if (id == null) return false;
    var session = authenticated.get(id);
    return session != null && clock.instant().isBefore(session.expiresAt());
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(
        new ChannelInterceptor() {
          @Override
          public Message<?> preSend(Message<?> message, MessageChannel channel) {
            var frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
            if (frame == null || frame.getCommand() == null) return message;
            switch (frame.getCommand()) {
              case CONNECT, STOMP -> {
                String header = frame.getFirstNativeHeader("Authorization");
                frame.removeNativeHeader("Authorization");
                if (header == null || !header.startsWith("Bearer ") || frame.getUser() != null) {
                  return deny(frame);
                }
                try {
                  var session = jwt.parseAccessSession(header.substring(7));
                  identity.verify(session.user());
                  frame.setUser(new RealtimePrincipal(session.user()));
                  authenticated.put(frame.getSessionId(), session);
                } catch (ApiException ex) {
                  return deny(frame);
                }
              }
              case SUBSCRIBE -> {
                boolean changes =
                    "/user/queue/changes".equals(frame.getDestination())
                        && "changes".equals(frame.getSubscriptionId());
                boolean acknowledgements =
                    "/user/queue/chat-acks".equals(frame.getDestination())
                        && "chat-acks".equals(frame.getSubscriptionId());
                boolean ready =
                    "/app/ready".equals(frame.getDestination())
                        && "ready".equals(frame.getSubscriptionId());
                if (!current(frame.getSessionId())
                    || frame.getUser() == null
                    || !(changes || acknowledgements || ready)) return deny(frame);
              }
              case SEND -> {
                if (!current(frame.getSessionId())
                    || frame.getUser() == null
                    || !"/app/chat.send".equals(frame.getDestination())) return deny(frame);
              }
              case UNSUBSCRIBE, DISCONNECT -> {}
              default -> {
                return deny(frame);
              }
            }
            return message;
          }
        });
  }

  private Message<?> deny(StompHeaderAccessor frame) {
    String id = frame.getSessionId();
    if (id == null) return null;
    authenticated.remove(id);
    var socket = sockets.get(id);
    if (socket != null) {
      try {
        socket.close(
            CloseStatus.POLICY_VIOLATION.withReason("Kết nối hoặc đích nhận không hợp lệ"));
      } catch (IOException ex) {
        // The session is already ineligible for both inbound and outbound messages.
      }
    }
    return null;
  }
}
