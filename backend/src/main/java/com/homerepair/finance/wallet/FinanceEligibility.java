package com.homerepair.finance.wallet;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.finance.policy.FinancePolicy;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.wallet.Standing.Restriction;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Financial eligibility for new work. Quotations are checked when submitted or edited; the
 * acceptance re-validates atomically under the wallet lock (see {@code FinanceBookingListener}).
 * Existing bookings are never blocked.
 */
@Component
public class FinanceEligibility {

  private final WalletStore wallets;
  private final DebtBook debts;
  private final FinancePolicyService policies;
  private final Clock clock;

  public FinanceEligibility(
      WalletStore wallets, DebtBook debts, FinancePolicyService policies, Clock clock) {
    this.wallets = wallets;
    this.debts = debts;
    this.policies = policies;
    this.clock = clock;
  }

  public Standing standing(Wallet wallet, FinancePolicy policy) {
    var now = clock.instant();
    return Standing.of(wallet, policy, debts.overdue(wallet.id(), now), debts.nextDue(wallet.id()));
  }

  /** Estimated commission of a quotation with the current policy (labor only). */
  public long estimateCommission(long laborCost) {
    return FinancePolicy.commission(laborCost, policies.current().commissionRateBps());
  }

  /** Blocking restrictions for a worker taking on {@code commission} more (no lock). */
  @Transactional(readOnly = true)
  public List<Restriction> blockers(long profileId, long commission) {
    var wallet = wallets.findByProfile(profileId);
    if (wallet.isEmpty()) {
      // No wallet yet: zero balances, so only the debt limit counts.
      long limit = policies.current().debtLimit();
      return limit >= commission ? List.of() : List.of(Restriction.INSUFFICIENT_CAPACITY);
    }
    return standing(wallet.get(), policies.current()).blockersFor(commission);
  }

  /** Throws 409 WORKER_FINANCIALLY_RESTRICTED when the worker cannot take on the commission. */
  public void require(long profileId, long commission) {
    fail(blockers(profileId, commission));
  }

  public static void fail(List<Restriction> blockers) {
    if (!blockers.isEmpty()) {
      throw new ApiException(
          ErrorCode.WORKER_FINANCIALLY_RESTRICTED,
          Map.of(
              "restrictions", blockers.stream().map(Enum::name).collect(Collectors.joining(","))));
    }
  }
}
