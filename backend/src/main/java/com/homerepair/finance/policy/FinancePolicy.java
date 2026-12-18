package com.homerepair.finance.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

/**
 * One immutable version of the financial policy. Amounts are VND; the commission rate is in basis
 * points (1000 = 10%).
 */
public record FinancePolicy(
    long id,
    int commissionRateBps,
    long debtLimit,
    int debtRepaymentDays,
    long minDeposit,
    long minWithdrawal,
    int settlementHours,
    long withdrawalFee,
    long cancellationFee,
    String reason,
    String createdBy,
    Instant createdAt) {

  public BigDecimal commissionRate() {
    return BigDecimal.valueOf(commissionRateBps).movePointLeft(4);
  }

  public Duration settlementPeriod() {
    return Duration.ofHours(settlementHours);
  }

  public Duration repaymentPeriod() {
    return Duration.ofDays(debtRepaymentDays);
  }

  /** Commission on the commissionable amount at the given rate, rounded half up (integer VND). */
  public static long commission(long commissionable, int rateBps) {
    return BigDecimal.valueOf(commissionable)
        .multiply(BigDecimal.valueOf(rateBps))
        .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP)
        .longValueExact();
  }
}
