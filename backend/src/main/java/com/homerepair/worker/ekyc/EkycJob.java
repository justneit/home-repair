package com.homerepair.worker.ekyc;

import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls the queue. Provider calls take many seconds, so they run on their own thread instead of
 * blocking the scheduler shared with the other jobs. Disabled in automated tests.
 */
@Component
@ConditionalOnProperty(
    name = "app.ekyc.scheduler.enabled",
    havingValue = "true",
    matchIfMissing = true)
class EkycJob {
  private static final Logger log = LoggerFactory.getLogger(EkycJob.class);
  private final EkycService service;
  private final AtomicBoolean running = new AtomicBoolean();

  EkycJob(EkycService service) {
    this.service = service;
  }

  @Scheduled(
      fixedDelayString = "${app.ekyc.scheduler.delay:10s}",
      initialDelayString = "${app.ekyc.scheduler.delay:10s}")
  void poll() {
    if (!service.enabled() || !running.compareAndSet(false, true)) return;
    Thread.ofVirtual().name("ekyc").start(this::drain);
  }

  private void drain() {
    try {
      while (service.runNext()) {
        // Continue until the queue is empty.
      }
    } catch (RuntimeException ex) {
      log.error("eKYC job failed", ex);
    } finally {
      running.set(false);
    }
  }
}
