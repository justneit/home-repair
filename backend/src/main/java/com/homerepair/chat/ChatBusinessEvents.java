package com.homerepair.chat;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.realtime.RealtimeChanges;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class ChatBusinessEvents {
  private final JdbcClient db;
  private final RealtimeChanges realtime;

  public ChatBusinessEvents(JdbcClient db, RealtimeChanges realtime) {
    this.db = db;
    this.realtime = realtime;
  }

  public void quotationSubmitted(Quotation quote) {
    long customer = quote.getRequest().getCustomer().getId();
    long worker = quote.getWorker().getUser().getId();
    var at = DatabaseUtc.write(quote.getSubmittedAt());
    db.sql(
            """
            INSERT INTO chat_conversations (service_request_id,customer_id,worker_id,quotation_id,activity_at)
            VALUES (?,?,?,?,?)
            ON DUPLICATE KEY UPDATE activity_at = ?, purged_at = NULL, quotation_id = ?
            """)
        .params(quote.getRequest().getId(), customer, worker, quote.getId(), at, at, quote.getId())
        .update();
    realtime.chat(customer, worker);
  }

  public void quotationChanged(Quotation quote) {
    realtime.chat(quote.getRequest().getCustomer().getId(), quote.getWorker().getUser().getId());
  }

  public void bookingChanged(long customer, long worker) {
    realtime.chat(customer, worker);
  }
}
