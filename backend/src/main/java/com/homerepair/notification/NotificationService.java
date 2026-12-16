package com.homerepair.notification;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.realtime.RealtimeChanges;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records a notification in the originating transaction and signals delivery after commit. */
@Service
public class NotificationService {

  private final JdbcClient db;
  private final RealtimeChanges realtime;

  public NotificationService(JdbcClient db, RealtimeChanges realtime) {
    this.db = db;
    this.realtime = realtime;
  }

  public record Notice(
      String key, String title, String destination, String fallback, Long conversationId) {
    public Notice(String key, String title, String destination) {
      this(key, title, destination, null, null);
    }
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void notify(long recipient, long actor, Notice notice, Instant at) {
    if (recipient == actor) return;
    int inserted =
        db.sql(
                """
                INSERT INTO in_app_notifications
                  (recipient_id,event_key,title,destination,fallback_destination,conversation_id,created_at)
                SELECT :recipient,:key,:title,:destination,:fallback,:conversation,:at
                WHERE :conversation IS NULL OR NOT EXISTS (
                  SELECT 1 FROM in_app_notifications
                  WHERE recipient_id = :recipient AND conversation_id = :conversation AND read_at IS NULL
                )
                ON DUPLICATE KEY UPDATE id = id
                """)
            .param("recipient", recipient)
            .param("key", notice.key())
            .param("title", notice.title())
            .param("destination", notice.destination())
            .param("fallback", notice.fallback())
            .param("conversation", notice.conversationId())
            .param("at", DatabaseUtc.write(at))
            .update();
    if (inserted > 0) realtime.notifications(recipient);
  }
}
