package com.homerepair.finance.support;

import com.homerepair.audit.AdminAudit;
import com.homerepair.common.persistence.DatabaseUtc;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only audit trail of financial actions (admin actions always carry a reason). Admin actions
 * are also copied to the central administrative audit log.
 */
@Component
public class FinanceAudit {

  private final JdbcClient db;
  private final Clock clock;
  private final AdminAudit central;

  public FinanceAudit(JdbcClient db, Clock clock, AdminAudit central) {
    this.db = db;
    this.clock = clock;
    this.central = central;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void admin(
      long adminId,
      String action,
      String targetType,
      Long targetId,
      String reason,
      String details) {
    record(adminId, "ADMIN", action, targetType, targetId, reason, details);
    central.record(
        new AdminAudit.Entry(
            adminId,
            action,
            action.equals("POLICY_CHANGED")
                ? AdminAudit.Category.POLICY
                : AdminAudit.Category.FINANCE,
            targetType,
            targetId,
            reason,
            null,
            details,
            "SUCCESS"),
        "FINANCE_AUDIT");
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(
      Long actorId,
      String role,
      String action,
      String targetType,
      Long targetId,
      String reason,
      String details) {
    db.sql(
            """
            INSERT INTO finance_audit_logs
              (actor_id, actor_role, action, target_type, target_id, reason, details, created_at)
            VALUES (?,?,?,?,?,?,?,?)
            """)
        .params(
            actorId,
            role,
            action,
            targetType,
            targetId,
            reason == null ? null : truncate(reason.strip(), 500),
            details == null ? null : truncate(details, 2000),
            DatabaseUtc.write(clock.instant()))
        .update();
  }

  private static String truncate(String value, int max) {
    return value.length() <= max ? value : value.substring(0, max);
  }
}
