package com.homerepair.finance.ledger;

/**
 * Accounts of the double-entry ledger. Worker accounts belong to one wallet and mirror its cached
 * balance column. "Natural" balances: credit-normal accounts grow with credits (money held for the
 * worker, platform revenue, amounts owed to customers); debit-normal accounts grow with debits
 * (money the platform holds at the provider, amounts workers owe, adjustments it absorbed).
 */
public enum LedgerAccount {
  /** Settled, withdrawable worker earnings. */
  WORKER_AVAILABLE(false, "available_balance"),
  /** Online earnings waiting for the settlement period. */
  WORKER_PENDING(false, "pending_balance"),
  /** Prepaid funds for platform fees (not ordinary earnings). */
  WORKER_DEPOSIT(false, "deposit_balance"),
  /** Funds held for withdrawals or disputes. */
  WORKER_LOCKED(false, "locked_balance"),
  /** What the worker owes the platform (commission debt, refund shortfalls). */
  WORKER_DEBT(true, "debt_balance"),
  /** Collected commission revenue. */
  PLATFORM_COMMISSION(false, null),
  /** Withdrawal fees. */
  PLATFORM_FEES(false, null),
  /** Money held by the platform at the payment provider / bank (simulated). */
  PROVIDER_CLEARING(true, null),
  /** Excess or duplicate customer payments that must be refunded. */
  CUSTOMER_REFUNDS_PAYABLE(false, null),
  /** Compensating entries made by administrators. */
  PLATFORM_ADJUSTMENTS(true, null);

  private final boolean debitNormal;
  private final String walletColumn;

  LedgerAccount(boolean debitNormal, String walletColumn) {
    this.debitNormal = debitNormal;
    this.walletColumn = walletColumn;
  }

  public boolean debitNormal() {
    return debitNormal;
  }

  /** The cached balance column of {@code worker_wallets}, or {@code null} for platform accounts. */
  public String walletColumn() {
    return walletColumn;
  }

  public boolean isWalletAccount() {
    return walletColumn != null;
  }
}
