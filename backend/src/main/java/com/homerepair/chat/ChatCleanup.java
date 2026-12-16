package com.homerepair.chat;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.storage.FileStorageService;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class ChatCleanup {
  private static final Logger log = LoggerFactory.getLogger(ChatCleanup.class);
  private final ChatStore store;
  private final JdbcClient db;
  private final ChatRetention retention;
  private final FileStorageService storage;
  private final Clock clock;
  private final TransactionTemplate transactions;

  ChatCleanup(
      ChatStore store,
      JdbcClient db,
      ChatRetention retention,
      FileStorageService storage,
      Clock clock,
      PlatformTransactionManager manager) {
    this.store = store;
    this.db = db;
    this.retention = retention;
    this.storage = storage;
    this.clock = clock;
    this.transactions = new TransactionTemplate(manager);
    this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Scheduled(
      fixedDelayString = "${app.chat.cleanup-delay}",
      initialDelayString = "${app.chat.cleanup-delay}")
  public void cleanup() {
    var now = clock.instant();
    var cutoff = now.minus(retention.purge());
    long after = 0;
    while (true) {
      var batch = store.due(cutoff, after);
      if (batch.isEmpty()) break;
      for (var round : batch) purge(round, now, cutoff);
      after = batch.getLast().quotationId();
    }
    storage.removeOrphans(
        ChatService.STORAGE_AREA,
        now.minus(Duration.ofDays(1)),
        key ->
            db.sql("SELECT COUNT(*) FROM chat_messages WHERE storage_key = ?")
                    .param(key)
                    .query(Long.class)
                    .single()
                > 0);
  }

  private void purge(ChatStore.DueRound round, java.time.Instant now, java.time.Instant cutoff) {
    try {
      transactions.executeWithoutResult(status -> {
        store.lockRequest(round.requestId());
        if (!store.isDue(round, cutoff)) return;
        var keys =
            db.sql(
                    """
                    SELECT storage_key FROM chat_messages WHERE quotation_id = ? AND storage_key IS NOT NULL
                    """)
                .param(round.quotationId())
                .query(String.class)
                .list();
        db.sql("DELETE FROM chat_messages WHERE quotation_id = ?")
            .param(round.quotationId())
            .update();
        db.sql(
                "UPDATE chat_conversations SET purged_at = ? WHERE id = ? AND quotation_id = ? AND purged_at IS NULL")
            .params(DatabaseUtc.write(now), round.conversationId(), round.quotationId())
            .update();
        keys.forEach(storage::deleteAfterCommit);
      });
    } catch (RuntimeException ex) {
      log.warn("Could not purge chat round {}", round.quotationId(), ex);
    }
  }
}
