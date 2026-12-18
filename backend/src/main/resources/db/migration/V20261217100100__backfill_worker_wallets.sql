-- One wallet per worker whose verification is currently approved. All balances start at zero.
-- Idempotent: workers that already have a wallet are skipped.
--
-- Migration policy for existing bookings: no payments, commissions, reservations or debts are
-- generated for historical bookings here. Bookings that were already waiting for payment get their
-- invoice only when someone opens the payment screen (from the final amounts fixed at the
-- customer's confirmation, with the booking's preserved commission rate); see docs/finance.md.

INSERT INTO worker_wallets (worker_profile_id, created_at, updated_at)
SELECT p.id, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM worker_profiles p
WHERE p.verification_status = 'APPROVED'
  AND NOT EXISTS (SELECT 1 FROM worker_wallets w WHERE w.worker_profile_id = p.id);
