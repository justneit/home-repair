# Financial system (payments, wallets, settlement)

Backend module: `com.homerepair.finance`. Frontend: `src/features/finance/`, pages in
`src/pages/payments/`, `src/pages/customer/CustomerPaymentsPage.tsx`,
`src/pages/worker/WorkerWalletPage.tsx`, `src/pages/worker/WorkerEarningsPage.tsx` and
`src/pages/admin/finance/`.

Migrations: `V20261217100000__create_finance_tables.sql` (all finance tables and the default policy)
and `V20261217100100__backfill_worker_wallets.sql` (one empty wallet per approved worker). No
historical booking is invoiced or charged retroactively: only bookings whose final amount is fixed
after the module is deployed get an invoice.

There is no cryptocurrency, no peer-to-peer transfer and no real-money payout. Withdrawals are
simulated; customer payments use VNPay **Sandbox** or cash.

## Business rules

All amounts are whole VND (`BIGINT`). The values below are the default policy; administrators change
them in **Admin › Tài chính › Chính sách**. Every change creates a new `finance_policies` row with a
reason and an audit record; nothing already issued is recalculated.

| Rule | Default |
| ---- | ------- |
| Commission | 10 % of labor + inspection fee, materials excluded, rounded half up |
| Debt limit | 200,000 ₫ — at or above it the worker cannot quote or be accepted |
| Debt repayment | 7 days; overdue debt also blocks quoting and acceptance |
| Minimum deposit | 50,000 ₫ (VNPay) |
| Minimum withdrawal | 50,000 ₫, fee 0 |
| Settlement period | 24 h after an online payment |

- **Invoice:** created when the customer confirms the result (booking `AWAITING_PAYMENT`) or when a
  booking is terminated with an inspection fee. It stores the rate in effect at confirmation, the
  labor, material and inspection amounts, the commission and the worker's share.
- **Commission reservation:** when a quotation is accepted the estimated commission is reserved
  against the worker's headroom (debt limit − debt − reservations) and released on cancellation.
- **Payment status:** `payment_status = PAID` and booking `COMPLETED` are set only after a verified
  payment: a signed VNPay IPN, a signed `querydr` answer, cash confirmed by both sides, or an admin
  resolution. The browser return page never marks anything paid.

### VNPay payment

1. The customer chooses VNPay; the backend creates a `payment_transactions` row (unique `txn_ref`) and
   a signed payment URL (`vnp_Version 2.1.0`, HMAC-SHA512).
2. VNPay calls the IPN `GET /api/v1/payments/vnpay/ipn` (public). The backend verifies the signature
   (`97`), the order (`01`), the amount (`04`), and already-processed orders (`02`), then answers `00`.
   Duplicates are idempotent.
3. On success the ledger posts `PROVIDER_CLEARING` → `PLATFORM_COMMISSION` + `WORKER_PENDING`, and a
   `worker_earnings` row waits for the settlement period.
4. The return page (`/payments/vnpay-return`) only displays a status. If the transaction is still
   pending, the backend asks VNPay (`querydr`) and applies a signed answer the same way as an IPN.
5. Money that arrives for an invoice that cannot take it (already paid, different amount) is held in
   `CUSTOMER_REFUNDS_PAYABLE` and an excess refund is opened for the admin.

### Cash payment

The customer declares a cash payment and the worker confirms receiving it (or the reverse). When both
agree, the invoice is paid and the commission is taken from the deposit, then the available balance;
any remainder becomes a debt (`worker_debts`, due in 7 days). If the two sides disagree, the payment
goes to the admin, who resolves it with a reason. A reminder goes out after 24 h without agreement;
the admin is alerted after 72 h.

### Worker wallet

| Balance | Meaning |
| ------- | ------- |
| Available | Settled earnings, withdrawable |
| Pending | Online earnings waiting for settlement |
| Deposit | Prepaid funds used for platform fees (not withdrawable as earnings) |
| Locked | Held for a withdrawal or a dispute |
| Debt | Commission owed to the platform |
| Reserved | Estimated commission of accepted bookings not yet paid |

Wallet balances are cached columns of `worker_wallets`; the authority is the ledger
(`ledger_entries` + `ledger_postings`). Every entry must balance (debits = credits) and has a unique
idempotency key, so a retried operation never posts twice. There is no endpoint that sets a balance.

- **Deposit:** VNPay, minimum 50,000 ₫. A deposit first repays debts, oldest first; the rest goes to
  the deposit balance.
- **Settlement:** a job moves earnings whose `settle_after` has passed from pending to available.
  Earnings first repay debts. A disputed earning is skipped. The job is idempotent and can also be
  run from the admin screen.
- **Bank account:** the worker registers one account (stored masked in views, e.g. `•••• 6789`); an
  admin verifies it. Withdrawals need a verified account.
- **Withdrawal (simulated):** requires an `Idempotency-Key` header; the amount moves to locked.
  Admin flow: `REQUESTED → APPROVED → PROCESSING → PAID`, or `REJECTED` (funds return to available).
  The worker can cancel a request that is `REQUESTED` or `APPROVED`. No money leaves the platform.

### Refunds

A refund is created by an admin (or by resolving a dispute) for part or all of a paid invoice. The
commission is reversed proportionally to the refunded commissionable amount (e.g. refunding a third of
the labor reverses a third of the commission); materials are refunded without commission. The worker's
share is taken from pending, then available, then deposit; any shortfall becomes a debt. Online
refunds go through the provider adapter; cash refunds are confirmed by the customer and the worker.

### Disputes

Either side can open a payment dispute with a reason. Only the affected funds are held: the related
earning is not settled and the chat of that booking is kept (the existing chat dispute hold also
applies while a payment dispute is open). The admin resolves it by releasing the funds or by ordering
a full or partial refund; both actions are audited.

### Admin corrections

Corrections are compensating ledger entries against `PLATFORM_ADJUSTMENTS` (available, deposit or
debt; increase or decrease). They need a reason of 10–500 characters, never make a balance negative
and are written to `finance_audit_logs`. The admin can also freeze a wallet and refund a deposit.

## Customer payment reminders

Every 30 minutes the workflow job checks unpaid invoices with booking payment status `PENDING`.
It sends one in-app notice per reached stage (24 and 72 hours after issue). At 72 hours,
quote acceptance returns `CUSTOMER_PAYMENT_OVERDUE` until the customer clears all qualifying
invoices. Active disputes and payments awaiting confirmation are excluded. Posting remains available.

## Ledger accounts

| Account | Normal side | Meaning |
| ------- | ----------- | ------- |
| `WORKER_AVAILABLE` / `PENDING` / `DEPOSIT` / `LOCKED` | credit | Worker balances (mirror wallet columns) |
| `WORKER_DEBT` | debit | What the worker owes |
| `PLATFORM_COMMISSION` | credit | Commission revenue |
| `PLATFORM_FEES` | credit | Withdrawal fees (0 by default) |
| `PROVIDER_CLEARING` | debit | Money at the provider / bank (simulated) |
| `CUSTOMER_REFUNDS_PAYABLE` | credit | Excess or duplicate payments to return |
| `PLATFORM_ADJUSTMENTS` | debit | Compensating entries by administrators |

**Admin › Tài chính › Đối soát** compares VNPay transactions with the ledger, and the integrity check
(`GET /api/v1/admin/finance/integrity`) verifies balanced entries, wallet columns against ledger
sums, debt rows and reservations.

Concurrency: operations lock rows in the order booking → invoice → transaction → wallet
(`SELECT … FOR UPDATE`) inside one transaction.

## APIs

| Area | Base path | Role |
| ---- | --------- | ---- |
| Customer payments | `/api/v1/customer/payments`, `/api/v1/customer/bookings/{id}/invoice` | CUSTOMER |
| Worker wallet | `/api/v1/worker/wallet/**`, `/api/v1/worker/earnings` | WORKER (also before approval) |
| Worker booking payment | `/api/v1/worker/bookings/{id}/invoice`, `…/payments/**`, `…/refunds/**` | APPROVED WORKER |
| VNPay | `GET /api/v1/payments/vnpay/ipn` (public), `/return`, `/transactions/{txnRef}`, `/mock/{txnRef}/complete` | authenticated |
| Admin | `/api/v1/admin/finance/**` | ADMIN |

The frontend refreshes finance data on the `finance` realtime signal; notifications use the existing
notification module.

## Configuration

Credentials live only in the backend environment (`.env`); never in `VITE_*` variables.

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `APP_VNPAY_MODE` | `auto` | `auto` = Sandbox when both credentials are set, otherwise mock; `sandbox`; `mock` |
| `VNPAY_TMN_CODE` | empty | Sandbox terminal code |
| `VNPAY_HASH_SECRET` | empty | Sandbox hash secret |
| `VNPAY_PAY_URL` | `https://sandbox.vnpayment.vn/paymentv2/vpcpay.html` | Payment page |
| `VNPAY_API_URL` | `https://sandbox.vnpayment.vn/merchant_webapi/api/transaction` | `querydr` / refund API |
| `APP_VNPAY_RETURN_URL` | `http://localhost:5173/payments/vnpay-return` | Frontend return page |
| `APP_VNPAY_EXPIRY` | `15m` | Payment URL lifetime |
| `APP_FINANCE_SCHEDULER_ENABLED` | `true` | Settlement, reconciliation and reminder jobs |
| `APP_FINANCE_SETTLEMENT_DELAY` | `5m` | Settlement job interval |
| `APP_FINANCE_RECONCILE_DELAY` | `5m` | Interval for querying stale pending transactions |
| `APP_FINANCE_REMINDER_DELAY` | `30m` | Cash reminder / escalation / overdue debt job interval |

### Mock mode (default for local development)

Without credentials the backend uses a local mock provider. Choosing VNPay opens
`/payments/vnpay-mock`, where you pick success, failure or cancel; the mock delivers a signed IPN
through the same code path as VNPay. The mock endpoint returns 404 in Sandbox mode. Tests always use
mock mode.

### VNPay Sandbox setup

1. Register a Sandbox merchant at https://sandbox.vnpayment.vn/devreg/ and note the **TMN code** and
   **hash secret** from the email.
2. Put them in `.env`:
   ```env
   VNPAY_TMN_CODE=<your tmn code>
   VNPAY_HASH_SECRET=<your hash secret>
   ```
3. VNPay must reach the IPN over the internet. Expose the backend, e.g. `ngrok http 8080`, and set the
   IPN URL in the Sandbox merchant portal to `https://<public host>/api/v1/payments/vnpay/ipn`.
   Without a reachable IPN, payments still complete when the customer returns (the backend queries
   `querydr`) or when the reconciliation job runs.
4. Set `APP_VNPAY_RETURN_URL` if the frontend is not at `http://localhost:5173`.
5. Restart the backend; the log shows the active VNPay mode. Pay with the Sandbox test card listed on
   the VNPay Sandbox documentation page.

## Known limitations

- Real Sandbox calls (`pay`, IPN, `querydr`, refund) have not been run against VNPay in this
  repository; they are covered only by mock-provider tests and signature tests. Verify them with real
  Sandbox credentials before a demo.
- Online refunds in mock mode are marked completed without a provider confirmation.
- Withdrawals are simulated; no bank transfer happens.
- Bank account numbers are stored in plain text in the database (masked in views), not encrypted.
- Ledger immutability is enforced by the application (no update/delete code paths), not by database
  triggers or permissions.
- Discounts are always 0; the policy's cancellation fee is stored but not charged; there is no
  warranty rework flow and no wallet closure flow.
- When a chat dispute was already resolved and a payment dispute later holds the same chat, resolving
  the chat dispute again may fail with a duplicate key.
- The startup booking realigner creates commission reservations for bookings it realigns.
