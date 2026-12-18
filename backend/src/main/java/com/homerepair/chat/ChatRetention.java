package com.homerepair.chat;

import com.homerepair.settings.SystemSettings;
import com.homerepair.settings.SystemSettings.Key;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * Chat retention periods. Defaults come from {@code app.chat.*}; administrators can change them in
 * the system settings. The purge period uses the lenient value so that shortening it never deletes
 * history earlier than the period in force when the conversation closed.
 */
@Component
class ChatRetention {
  private final SystemSettings settings;

  ChatRetention(SystemSettings settings) {
    this.settings = settings;
  }

  Duration grace() {
    return settings.duration(Key.CHAT_COMPLETION_GRACE_HOURS);
  }

  Duration history() {
    return settings.duration(Key.CHAT_HISTORY_DAYS);
  }

  Duration purge() {
    Duration purge = settings.lenientDuration(Key.CHAT_PURGE_DAYS);
    Duration history = history();
    return purge.compareTo(history) < 0 ? history : purge;
  }

  long sendLimitPerMinute() {
    return settings.count(Key.CHAT_SEND_LIMIT_PER_MINUTE);
  }
}
