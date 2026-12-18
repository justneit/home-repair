package com.homerepair.finance.wallet;

import java.time.Instant;

/** Cached balances of a worker wallet (the ledger is authoritative). */
public record Wallet(
    long id,
    long profileId,
    long available,
    long pending,
    long deposit,
    long locked,
    long debt,
    long reserved,
    String status,
    String statusReason,
    Instant createdAt) {

  public boolean frozen() {
    return "FROZEN".equals(status);
  }
}
