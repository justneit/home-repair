package com.homerepair.finance.wallet;

import com.homerepair.finance.policy.FinancePolicy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The worker's financial standing derived from the wallet, the policy and the debts.
 *
 * <p>Financial capacity = deposit + available + (debt limit − debt, at least 0) − reserved
 * commission. It is how much additional commission the worker can still take on. Pending earnings
 * are not counted because they can still be refunded.
 *
 * @param withdrawable available funds not needed to cover debt or existing reservations
 */
public record Standing(
    long capacity,
    long debtLimit,
    long overdueDebt,
    Instant nextDebtDue,
    long withdrawable,
    List<Restriction> restrictions) {

  public enum Restriction {
    WALLET_FROZEN,
    DEBT_LIMIT_REACHED,
    DEBT_OVERDUE,
    INSUFFICIENT_CAPACITY
  }

  public static Standing of(Wallet wallet, FinancePolicy policy, long overdue, Instant nextDue) {
    long headroom = Math.max(0, policy.debtLimit() - wallet.debt());
    long capacity = wallet.deposit() + wallet.available() + headroom - wallet.reserved();
    List<Restriction> restrictions = new ArrayList<>();
    if (wallet.frozen()) restrictions.add(Restriction.WALLET_FROZEN);
    if (wallet.debt() > 0 && wallet.debt() >= policy.debtLimit()) {
      restrictions.add(Restriction.DEBT_LIMIT_REACHED);
    }
    if (overdue > 0) restrictions.add(Restriction.DEBT_OVERDUE);
    if (capacity <= 0) restrictions.add(Restriction.INSUFFICIENT_CAPACITY);
    long keep = Math.max(0, wallet.reserved() - wallet.deposit() - headroom);
    long withdrawable =
        wallet.frozen() || overdue > 0 ? 0 : Math.max(0, wallet.available() - wallet.debt() - keep);
    return new Standing(capacity, policy.debtLimit(), overdue, nextDue, withdrawable, restrictions);
  }

  /** Restrictions for taking on {@code commission} more (empty when the worker may proceed). */
  public List<Restriction> blockersFor(long commission) {
    List<Restriction> blockers = new ArrayList<>(restrictions);
    blockers.remove(Restriction.INSUFFICIENT_CAPACITY);
    if (capacity < commission || (commission == 0 && capacity < 0)) {
      blockers.add(Restriction.INSUFFICIENT_CAPACITY);
    }
    return blockers;
  }

  public boolean restricted() {
    return !restrictions.isEmpty();
  }
}
