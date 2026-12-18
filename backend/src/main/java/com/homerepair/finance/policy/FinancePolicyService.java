package com.homerepair.finance.policy;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.support.FinanceAudit;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Versioned financial policy. Changing the policy inserts a new version; bookings keep the
 * commission rate they were confirmed with, so changes never apply retroactively.
 */
@Service
public class FinancePolicyService {

  /** A requested policy change; every field is required. */
  public record Change(
      BigDecimal commissionRate,
      Long debtLimit,
      Integer debtRepaymentDays,
      Long minDeposit,
      Long minWithdrawal,
      Integer settlementHours,
      Long withdrawalFee,
      Long cancellationFee,
      String reason) {}

  private static final String SELECT =
      """
      SELECT p.*, u.full_name AS created_by_name FROM finance_policies p
      LEFT JOIN users u ON u.id = p.created_by_id
      """;

  private final JdbcClient db;
  private final FinanceAudit audit;
  private final Clock clock;

  public FinancePolicyService(JdbcClient db, FinanceAudit audit, Clock clock) {
    this.db = db;
    this.audit = audit;
    this.clock = clock;
  }

  /** The policy in force now (the newest version). */
  @Transactional(readOnly = true)
  public FinancePolicy current() {
    return db.sql(SELECT + " ORDER BY p.id DESC LIMIT 1")
        .query(FinancePolicyService::map)
        .optional()
        .orElseThrow(() -> new IllegalStateException("No finance policy configured"));
  }

  @Transactional(readOnly = true)
  public FinancePolicy byId(long id) {
    return db.sql(SELECT + " WHERE p.id = ?")
        .param(id)
        .query(FinancePolicyService::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  @Transactional(readOnly = true)
  public List<FinancePolicy> history() {
    return db.sql(SELECT + " ORDER BY p.id DESC LIMIT 50").query(FinancePolicyService::map).list();
  }

  @Transactional
  public FinancePolicy change(long adminId, Change change) {
    validate(change);
    int rateBps =
        change.commissionRate().movePointRight(4).setScale(0, RoundingMode.HALF_UP).intValueExact();
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    FinancePolicy previous = current();
    db.sql(
            """
            INSERT INTO finance_policies
              (commission_rate_bps, debt_limit, debt_repayment_days, min_deposit, min_withdrawal,
               settlement_hours, withdrawal_fee, cancellation_fee, reason, created_by_id, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?)
            """)
        .params(
            rateBps,
            change.debtLimit(),
            change.debtRepaymentDays(),
            change.minDeposit(),
            change.minWithdrawal(),
            change.settlementHours(),
            change.withdrawalFee(),
            change.cancellationFee(),
            change.reason().strip(),
            adminId,
            DatabaseUtc.write(now))
        .update();
    FinancePolicy next = current();
    audit.admin(
        adminId,
        "POLICY_CHANGED",
        "POLICY",
        next.id(),
        change.reason(),
        "from #%d: rate=%d->%d bps, debtLimit=%d->%d, repaymentDays=%d->%d, minDeposit=%d->%d,"
                .formatted(
                    previous.id(),
                    previous.commissionRateBps(),
                    next.commissionRateBps(),
                    previous.debtLimit(),
                    next.debtLimit(),
                    previous.debtRepaymentDays(),
                    next.debtRepaymentDays(),
                    previous.minDeposit(),
                    next.minDeposit())
            + " minWithdrawal=%d->%d, settlementHours=%d->%d, withdrawalFee=%d->%d, cancellationFee=%d->%d"
                .formatted(
                    previous.minWithdrawal(),
                    next.minWithdrawal(),
                    previous.settlementHours(),
                    next.settlementHours(),
                    previous.withdrawalFee(),
                    next.withdrawalFee(),
                    previous.cancellationFee(),
                    next.cancellationFee()));
    return next;
  }

  private static void validate(Change c) {
    var errors = new java.util.LinkedHashMap<String, String>();
    if (c.commissionRate() == null
        || c.commissionRate().signum() < 0
        || c.commissionRate().compareTo(new BigDecimal("0.5")) > 0
        || c.commissionRate().scale() > 4) {
      errors.put("commissionRate", "Tỷ lệ hoa hồng từ 0% đến 50%, tối đa 2 chữ số thập phân.");
    }
    if (c.debtLimit() == null || c.debtLimit() < 0 || c.debtLimit() > 100_000_000) {
      errors.put("debtLimit", "Hạn mức công nợ từ 0 đến 100.000.000 ₫.");
    }
    if (c.debtRepaymentDays() == null || c.debtRepaymentDays() < 1 || c.debtRepaymentDays() > 90) {
      errors.put("debtRepaymentDays", "Thời hạn trả nợ từ 1 đến 90 ngày.");
    }
    if (c.minDeposit() == null || c.minDeposit() < 10_000 || c.minDeposit() > 100_000_000) {
      errors.put("minDeposit", "Mức nạp tối thiểu từ 10.000 ₫.");
    }
    if (c.minWithdrawal() == null
        || c.minWithdrawal() < 10_000
        || c.minWithdrawal() > 100_000_000) {
      errors.put("minWithdrawal", "Mức rút tối thiểu từ 10.000 ₫.");
    }
    if (c.settlementHours() == null || c.settlementHours() < 0 || c.settlementHours() > 720) {
      errors.put("settlementHours", "Thời gian chờ đối soát từ 0 đến 720 giờ.");
    }
    if (c.withdrawalFee() == null
        || c.withdrawalFee() < 0
        || (c.minWithdrawal() != null && c.withdrawalFee() >= c.minWithdrawal())) {
      errors.put("withdrawalFee", "Phí rút tiền phải nhỏ hơn mức rút tối thiểu.");
    }
    if (c.cancellationFee() == null
        || c.cancellationFee() < 0
        || c.cancellationFee() > 10_000_000) {
      errors.put("cancellationFee", "Phí hủy từ 0 đến 10.000.000 ₫.");
    }
    if (c.reason() == null
        || c.reason().strip().length() < 10
        || c.reason().strip().length() > 500) {
      errors.put("reason", "Nhập lý do thay đổi (10–500 ký tự).");
    }
    if (!errors.isEmpty()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.copyOf(errors));
    }
  }

  static FinancePolicy map(ResultSet rs, int row) throws SQLException {
    return new FinancePolicy(
        rs.getLong("id"),
        rs.getInt("commission_rate_bps"),
        rs.getLong("debt_limit"),
        rs.getInt("debt_repayment_days"),
        rs.getLong("min_deposit"),
        rs.getLong("min_withdrawal"),
        rs.getInt("settlement_hours"),
        rs.getLong("withdrawal_fee"),
        rs.getLong("cancellation_fee"),
        rs.getString("reason"),
        rs.getString("created_by_name"),
        DatabaseUtc.read(rs, "created_at"));
  }
}
