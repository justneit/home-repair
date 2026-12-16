package com.homerepair.chat;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
record ChatRetention(Duration grace, Duration history, Duration purge) {
  ChatRetention(
      @Value("${app.chat.completion-grace}") Duration grace,
      @Value("${app.chat.history-retention}") Duration history,
      @Value("${app.chat.purge-retention}") Duration purge) {
    if (grace.isNegative() || history.isNegative() || purge.compareTo(history) < 0) {
      throw new IllegalArgumentException("Invalid chat retention periods");
    }
    this.grace = grace;
    this.history = history;
    this.purge = purge;
  }
}
