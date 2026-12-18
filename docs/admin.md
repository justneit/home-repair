# Administration system

Backend: `com.homerepair.admin` (users, bookings, reports, dashboard), `com.homerepair.dispute`
(dispute cases), `com.homerepair.settings` (system settings), `com.homerepair.audit` (central audit
log). Frontend: `src/features/admin/`, `src/features/disputes/`, pages in `src/pages/admin/` and
`src/pages/disputes/`, sidebar in `src/app/layouts/AdminSidebar.tsx`.

Migration: `V20261218160000__admin_operations.sql` creates `admin_audit_logs` (with a backfill from the
existing finance, verification and moderation records), `dispute_cases`, `dispute_case_entries`,
`dispute_case_attachments`, `user_account_actions`, `system_settings` and `system_setting_changes`,
and adds the `ADMIN_CANCELLED` closure reason.

Every endpoint under `/api/v1/admin/**` requires the `ADMIN` role. There is a single admin level.
Every write needs a reason and is recorded in the audit log in the same transaction. All figures come
from the database; nothing is simulated.

## Navigation

| Group | Pages |
| ----- | ----- |
| Tổng quan | `/admin` dashboard |
| Quản lý người dùng | users, worker verification |
| Vận hành dịch vụ | service requests, bookings, disputes, categories, review moderation |
| Quản lý tài chính | existing finance pages (`/admin/finance/**`) |
| Báo cáo & phân tích | `/admin/reports` |
| Cài đặt & nhật ký | `/admin/settings`, `/admin/audit-logs` |

## Dashboard (`GET /api/v1/admin/dashboard?from&to`)

- **KPIs:** each KPI is shown with the value for the previous period of the same length.
- **Snapshot counts:** customers, workers, verified workers, pending verifications, active disputes.
- **Charts:** registration and booking trends, category distribution, booking status distribution.
- **Recent activity:** latest users, requests, bookings, dispute cases and admin actions.
- **Task center** (each task links to its page):
  - pending verifications;
  - active disputes;
  - disputes whose evidence is overdue;
  - pending withdrawals;
  - reported reviews;
  - overdue debts;
  - reconciliation issues;
  - pending cash confirmations;
  - refunds;
  - bank accounts awaiting review.

## Users (`/api/v1/admin/users`)

- **Finding users:** search, filter (role, account status, verification) and sort, with pagination.
- **Detail view:** account, activity counts, requests, bookings, disputes and the history of account actions.
- **Workers:** the detail also shows verification, profile, rating, wallet and debts. These reuse the existing workflows.
- **Suspend** (`POST /{id}/suspend`, reason required):
  - sets the account to `SUSPENDED`;
  - bumps `session_version`, so live access tokens stop working;
  - revokes refresh tokens and blocks login.
  - Suspended customers cannot post requests or accept quotations. Suspended workers cannot quote or be booked.
  - History is kept.
- **Restore** (`POST /{id}/restore`) and **warn** (`POST /{id}/warnings`) also require a reason.
- **What admins cannot do:** delete users, change roles, see passwords, or suspend an administrator.
- **Independent states:** account status, worker verification, availability and financial restrictions (debt limits) stay separate.

## Service requests and bookings

- **Read-only inspection:** `GET /api/v1/admin/service-requests[/{id}]` and `/bookings[/{id}]` show the request, quotations, booking timeline, adjustments, invoice, payments and reviews.
- **Admin cancellation** (`POST /bookings/{id}/cancel`, reason required): only for `CONFIRMED` and `ON_THE_WAY` bookings. It goes through `BookingWorkflow` with closure reason `ADMIN_CANCELLED` and notifies both parties.
- **No overrides:** there is no endpoint to set a status, a price or a balance directly.

## Disputes

**Categories:**
- late arrival, no-show, poor quality, incomplete service;
- unauthorized charge, property damage, payment refusal, cash payment, refund;
- inappropriate behavior, other.

Some categories are only offered to the role they apply to.

**Lifecycle:** `OPEN → UNDER_REVIEW ⇄ AWAITING_EVIDENCE → RESOLVED → CLOSED`. A participant can also withdraw a case (`WITHDRAWN`).

**Rules:**
- A booking has at most one active case; a unique `active_key` makes this race-free.
- Participants (`/api/v1/customer/disputes`, `/api/v1/worker/disputes`) can:
  - open a case for their own booking within `DISPUTE_FILING_DAYS`;
  - add statements and images;
  - see their own and the other party's statements and the admin's public messages, but never internal notes;
  - withdraw an open case.
- The filer may ask to suspend service. The booking then becomes `DISPUTED`.
- Admins (`/api/v1/admin/disputes`) see the booking, quotation, invoice, payments, evidence and statements.
  - Chat history is reached through the existing chat dispute access. It is available only while a case is active and every access is audited.
  - Admins can start review, request evidence (due after `DISPUTE_EVIDENCE_DAYS`), add internal or public notes, resolve and close.
- **Resolution** (`POST /{id}/resolution`, revision checked):
  - **Outcome:** `UPHELD`, `PARTIALLY_UPHELD` or `DISMISSED`. Fault is never presumed; dismissing a case cannot refund.
  - **Booking decision when the booking is `DISPUTED`:**
    - resume the service;
    - settle through finance's `resolveBookingDispute`, which supports a corrected amount;
    - or terminate.
  - **Booking decision when it is `CONFIRMED` or `ON_THE_WAY`:** approve cancellation.
  - **Held payment:** the existing payment dispute is resolved as `PAYABLE` / `ADJUSTED` / `WAIVED` before payment, or `RELEASED` / `REFUNDED` after payment.
  - **Partial refunds** use the existing refund service. A VNPay refund runs after commit.
  - **Cash:** a pending cash payment can be confirmed only with `PAYABLE`.
  - **Sanction (optional):** a warning or a suspension of one party.
  - The booking is locked first, then the case; a second concurrent resolution gets `409`.
- Legacy booking disputes and finance payment disputes are linked to a case automatically (`DisputeCaseLinker`), so there is one case per incident.
- **Chat retention:** chat history is not purged while a case is active.
- **Notifications:** every step notifies the participants through `NotificationService`. Each notice has a unique event key, so no duplicates.

## Reports (`GET /api/v1/admin/reports/{kind}`)

**Kinds:** `users`, `services`, `workers`, `finance`, `quality`.

**Parameters:**
- `from`/`to` (Vietnam calendar days, at most about 3 years);
- `granularity` `DAY|MONTH|YEAR`;
- `categoryId`, `province`, `status`.

Invalid filters return `400`. All aggregation happens in SQL on the backend. `GET /{kind}/export` returns a CSV file (UTF-8 BOM, opens in Excel) and is audited as `REPORT_EXPORTED`.

**Formulas:**

- **Completion / cancellation rate:** among bookings confirmed in the period that reached a final state:
  - completion rate = `COMPLETED / (COMPLETED + CANCELLED + TERMINATED)`;
  - cancellation rate = `CANCELLED / (same)`.
  - A rate with a zero denominator is shown as "—" (null), never 0 %.
- **Cancellation attribution:** by `closure_reason` (customer, worker, system, admin).
- **GMV:** total of invoices paid in the period (by `paid_at`).
- **Commission recognized:** commission on those invoices. **Net commission** = recognized − commission reversed by refunds.
- **Outstanding commission:** commission debt incurred (cash jobs) minus repayments, from `worker_debts` and the `WORKER_DEBT` ledger account.
- **Commission collected** = net commission − debt incurred + debt repaid.
- **Platform revenue** = net commission + platform fees (ledger `PLATFORM_FEES`).
- **Worker earnings:** the worker share of paid invoices.
- **Never revenue:** customer deposits, wallet top-ups and withdrawals. They are reported separately as money movements.
- **Averages:** ratings and response times exclude rows without a value; an average with no rows is null.

## System settings (`/api/v1/admin/settings`)

| Key | Range | Default |
| --- | ----- | ------- |
| `REVIEW_SUBMISSION_DAYS` | 1–365 days | 30 |
| `REVIEW_EDIT_DAYS` | 0–90 days | 7 |
| `CHAT_COMPLETION_GRACE_HOURS` | 0–168 h | from `app.chat.*` |
| `CHAT_HISTORY_DAYS` | 1–365 days | from `app.chat.*` |
| `CHAT_PURGE_DAYS` | 7–1825 days | from `app.chat.*` |
| `CHAT_SEND_LIMIT_PER_MINUTE` | 5–200 | 25 |
| `DISPUTE_FILING_DAYS` | 1–365 days | 30 |
| `DISPUTE_EVIDENCE_DAYS` | 1–30 days | 3 |

- **Changing a value:** `PUT /{key}` takes `{value, expectedVersion, reason}`. A stale version gets `409`.
- **Change records:** each change stores the previous value, new value, effective time and admin in `system_setting_changes`, and writes a `POLICY` audit record.
- **No retroactive effect:**
  - When the review windows or the chat purge period are decreased, the longer previous value keeps applying until it has elapsed since the change.
  - Chat with an active dispute case is never purged, whatever the setting.
- **Finance policy** (commission, debt limit, deposits, withdrawals) stays in the versioned finance policy page.
- **Kept out of admin settings:** secrets and infrastructure (payment credentials, JWT, database, mail, maps). They stay in environment variables.

## Audit log (`/api/v1/admin/audit-logs`)

- **Append-only:** `admin_audit_logs` has no update or delete endpoint.
- **Same transaction:** records are written inside the action's transaction, so a rolled-back action leaves no record.
- **Filters:** category, action, admin, resource, outcome, date, text. Each record also has a detail view.
- **Masking:** values are sanitized before storage.
  - Long digit sequences (bank accounts, identity numbers, phones) keep their last four digits.
  - Email addresses are masked.
  - Passwords, tokens, payment secrets and identity document images are never written.

## Limitations

- **Audit immutability** is enforced by the application (no update or delete path), not by database triggers or permissions.
- **Export** is CSV only. Excel opens it correctly; there is no native `.xlsx`, so no new dependency was added. Text cells starting with `= + - @`, tab or CR are prefixed with `'` against formula injection.
- **Worker performance report** lists at most 200 workers per query.
- **Commission collected** counts all `WORKER_DEBT` repayments in the period, including debt from earlier periods.
- **Admin roles:** there are no multi-level admin roles, no external BI and no automated fraud detection.
