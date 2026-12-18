package com.homerepair.finance.support;

import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.realtime.RealtimeChanges;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * In-app notifications for financial events (stored in the originating transaction) plus a
 * "finance" realtime signal so open wallet and payment screens refresh from the API.
 */
@Component
public class FinanceNotifications {

  public static final String WALLET = "/worker/wallet";

  private final NotificationService notifications;
  private final RealtimeChanges realtime;
  private final JdbcClient db;
  private final Clock clock;

  public FinanceNotifications(
      NotificationService notifications, RealtimeChanges realtime, JdbcClient db, Clock clock) {
    this.notifications = notifications;
    this.realtime = realtime;
    this.db = db;
    this.clock = clock;
  }

  /** Notifies one user. {@code key} makes the notification idempotent per recipient. */
  public void user(long recipient, Long actor, String key, String title, String destination) {
    notifications.notify(
        recipient, actor == null ? 0 : actor, new Notice(key, title, destination), clock.instant());
    realtime.finance(recipient);
  }

  /** The worker (user id) of a wallet. */
  public void wallet(long walletId, Long actor, String key, String title, String destination) {
    db.sql(
            """
            SELECT p.user_id FROM worker_wallets w JOIN worker_profiles p ON p.id = w.worker_profile_id
            WHERE w.id = ?
            """)
        .param(walletId)
        .query(Long.class)
        .optional()
        .ifPresent(user -> user(user, actor, key, title, destination));
  }

  /** Every active administrator. */
  public void admins(Long actor, String key, String title, String destination) {
    var admins =
        db.sql("SELECT id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id")
            .query(Long.class)
            .list();
    for (long admin : admins) {
      user(admin, actor, key, title, destination);
    }
  }
}
