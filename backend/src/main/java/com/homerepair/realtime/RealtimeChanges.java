package com.homerepair.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** The socket signals changes only. Clients reconcile against authorized, persisted API data. */
@Component
public class RealtimeChanges {

  private static final Logger log = LoggerFactory.getLogger(RealtimeChanges.class);
  private final ApplicationEventPublisher events;
  private final SimpMessagingTemplate broker;

  public RealtimeChanges(ApplicationEventPublisher events, SimpMessagingTemplate broker) {
    this.events = events;
    this.broker = broker;
  }

  public record Change(long userId, String resource) {}

  public void chat(long customerId, long workerId) {
    events.publishEvent(new Change(customerId, "chat"));
    events.publishEvent(new Change(workerId, "chat"));
  }

  public void notifications(long userId) {
    events.publishEvent(new Change(userId, "notifications"));
  }

  /** Wallet, payment or other financial data of the user changed. */
  public void finance(long userId) {
    events.publishEvent(new Change(userId, "finance"));
  }

  @TransactionalEventListener
  void dispatch(Change change) {
    try {
      broker.convertAndSendToUser(
          String.valueOf(change.userId()), "/queue/changes", change.resource());
    } catch (RuntimeException ex) {
      log.warn("Could not send a realtime change signal", ex);
    }
  }
}
