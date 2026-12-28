# Homivo bookings and service execution

A booking is created automatically when the customer accepts a quotation; the worker does not
confirm again. The booking then carries the job through execution, price adjustments, appointment
changes, completion and the hand-over to payment (Phase 11). Backend module:
`com.homerepair.booking`; frontend feature: `frontend/src/features/bookings/`.

The **service request** (what the customer needs) and the **booking** (the agreed appointment with
one worker) are separate entities. A request has at most one live booking (`active_request_id`
unique key); after a worker cancellation the customer can reopen the request and a later
acceptance creates a new booking, so earlier bookings stay in the history.

## Scheduling and arrival rules

Quotes expire 48 hours after submission or revision. Acceptance and schedule changes require at
least 30 minutes of lead time. Allow 15 minutes between jobs. Times are local to Vietnam.

- Departure opens two hours before the appointment. Once on the way, the worker can
  POST to `/arrive` without a body to check in. The booking remains `ON_THE_WAY`.
  The customer sees a six-digit code on the booking, valid for 15 minutes. Share it only after
  meeting the worker. POST `{"code":"123456"}` to the same route to confirm. Five wrong
  attempts lock the code. Request a new code once the 15-minute window ends.
- Both parties can POST to `/request-contact` on their booking once per 15 minutes near the
  appointment. Each request sends an in-app notification and records a timeline entry.
- Reminders run every five minutes. They cover the hour before the appointment, the scheduled
  start, open requests without quotes after 24 hours, and pending reports after 2, 24 and
  48 hours. Admins see a queue from 48 hours and receive a notice at 72 hours.
  There is no automatic approval or collection.
- Resolve active bookings, pending payments and disputed bookings before revoking approval.
- Schema changes are in `V20261228132000__booking_arrival_and_adjustment_evidence.sql`.

## Creation (acceptance)

`CustomerQuotationService.accept` publishes `QuotationAccepted` inside its transaction;
`BookingCreationListener` handles it synchronously, so acceptance and booking creation commit or
roll back together. Lock order: customer → request → quotations → worker profile. Under the worker
profile lock the listener checks the worker's schedule and fails with 409
`BOOKING_SCHEDULE_CONFLICT` if the appointment overlaps another booking in `CONFIRMED`,
`ON_THE_WAY`, `ARRIVED` or `IN_PROGRESS` (`BookingStatus.BLOCKING_SCHEDULE`). Concurrent
acceptances for the same worker are therefore serialized; only one overlapping booking can win.

The booking snapshots, independent of later changes to the quotation or request:

- quotation, worker, customer;
- appointment (Vietnam local date/time, duration) plus the UTC `starts_at`/`ends_at` used for
  overlap checks;
- labor, material, inspection fee, total, `price_version` = 1, and the preserved
  `commission_rate_bps`;
- address and contact (same columns as the request snapshot).

Overlaps are also prevented earlier: a worker cannot submit or edit a quotation whose appointment
overlaps one of their bookings (field error on `appointmentDate`), and customers see such
quotations as not acceptable (`unavailableReason: SCHEDULE_CONFLICT`).

### Existing data

`V20261205100100__backfill_bookings_for_assigned_requests.sql` creates the missing booking (with a
`SYSTEM` `CREATED` event) for every request that was `ASSIGNED` before this module existed. It is
idempotent and changes nothing else. Because Hibernate writes `TIME` values shifted by the JVM
time zone, SQL alone cannot derive the exact UTC instant, so `BackfilledScheduleRealigner` (an
idempotent startup runner) recomputes `starts_at`/`ends_at` of backfilled bookings from the
appointment as the application reads it.

## Status model

| Booking status | Meaning | Request status |
| --- | --- | --- |
| `CONFIRMED` | Appointment confirmed | `ASSIGNED` |
| `ON_THE_WAY` | Departed or waiting for a code | `IN_PROGRESS` |
| `ARRIVED` | Worker on site, inspecting | `IN_PROGRESS` |
| `IN_PROGRESS` | Repair under the approved price | `IN_PROGRESS` |
| `AWAITING_CONFIRMATION` | Report submitted, customer reviews | `IN_PROGRESS` |
| `AWAITING_PAYMENT` | Customer confirmed; final amount fixed | `AWAITING_PAYMENT` |
| `COMPLETED` | Paid (verified VNPay payment, confirmed cash or admin resolution) | `COMPLETED` |
| `CANCELLED` | Cancelled before execution or no-show | `CANCELLED`, or `WORKER_CANCELLED` (reopenable) |
| `TERMINATED` | Stopped after inspection | `TERMINATED` |
| `DISPUTED` | Dispute opened; no further actions | `DISPUTED` |

Main flow: `CONFIRMED → ON_THE_WAY → ARRIVED → IN_PROGRESS → AWAITING_CONFIRMATION →
AWAITING_PAYMENT`; `AWAITING_CONFIRMATION → IN_PROGRESS` when the customer reports an issue.
Transitions are validated in `BookingStatus` and in the `Booking` aggregate; every change records a
`booking_events` row (action, from/to status, note or reason, actor and role, time), and the
request status is kept in sync in the same transaction. The server computes the operations each
side may perform now (`actions` in every response); the UI only shows those.

Exceptional cases (all require a reason of 5–500 characters):

| Case | Who | When | Result |
| --- | --- | --- | --- |
| Cancel | customer | `CONFIRMED`, `ON_THE_WAY` | `CANCELLED` (`CUSTOMER_CANCELLED`); request `CANCELLED` |
| Cancel | worker | `CONFIRMED`, `ON_THE_WAY` | `CANCELLED` (`WORKER_CANCELLED`); request `WORKER_CANCELLED` |
| Worker no-show | customer | before execution, ≥ 30 min after the start | `CANCELLED` (`WORKER_NO_SHOW`); request `WORKER_CANCELLED` |
| Customer no-show | worker | `ON_THE_WAY`, 15 minutes after both check-in and scheduled start | `CANCELLED` (`CUSTOMER_NO_SHOW`); request `CANCELLED` |
| Unable to repair | worker | `ARRIVED`, `IN_PROGRESS` | `TERMINATED`, no fee |
| Adjustment rejected | worker | latest adjustment rejected | `TERMINATED`, no fee |
| Decline repair | customer | `ARRIVED` (after the inspection, before work starts) | `TERMINATED`, agreed inspection fee payable |
| Dispute | either | `ARRIVED`, `IN_PROGRESS`, `AWAITING_CONFIRMATION` | `DISPUTED` |

After `WORKER_CANCELLED` the customer may reopen the request (`POST
/service-requests/{id}/reopen`): it returns to `OPEN`, the old accepted quotation is closed with
`BOOKING_CANCELLED`, and workers may quote again. No fees are charged automatically and disputes
are not resolved by the system.

## Price adjustments

- Only the assigned worker, in `ARRIVED` or `IN_PROGRESS`, can propose revised labor (≥ 10,000 ₫)
  and material costs with a reason (10–1000 characters). One pending adjustment at a time (unique
  `pending_booking_id`).
- The price changes only when the customer approves (`price_version` + 1). Rejected, withdrawn and
  cancelled proposals are kept with previous and proposed amounts.
- While an adjustment is pending the worker cannot start work (409
  `BOOKING_ADJUSTMENT_PENDING`) and cannot submit the completion report.
- After a rejection the worker may continue under the current price, propose again, or terminate
  with `ADJUSTMENT_REJECTED`.
- The inspection fee is charged only when it was part of the accepted quotation and the worker was
  on site and the customer explicitly declined (`CUSTOMER_DECLINED`). Pending inspection
  fees appear in the payment filter even when the booking is terminated.
- A higher total requires a photo. Submit multipart `data` (JSON) and `evidence` (image).
  JSON remains available for other changes. The customer can GET
  `/bookings/{id}/adjustments/{aid}/evidence`. Higher commission requires sufficient
  additional capacity under the wallet lock. Admin booking details show the worker's
  share of inspected jobs with proposed increases and the share subsequently stopped.

## Appointment changes

Either side may propose a new date/time in `CONFIRMED` or after a reported issue in `IN_PROGRESS` (same duration, at least 30 minutes ahead, at most 60
days ahead). Pending follow-up proposals block completion and price changes. The other side accepts or rejects it; the proposer may withdraw it. Accepting locks the
worker profile and re-checks overlaps (409 `BOOKING_SCHEDULE_CONFLICT`). The worker cannot depart
while a proposal is pending (409 `BOOKING_RESCHEDULE_PENDING`). All proposals are kept.

Unanswered proposals expire after 24 hours, when fewer than 30 minutes remain before the
proposed start, or at the original start if that was still ahead when proposed, whichever
comes first. The original schedule remains in place.

The minute job closes a still-confirmed appointment 24 hours after its scheduled end with
reason `INACTIVE` unless a live proposal or dispute exists. It releases the reservation and
allows the customer to reopen the request. For a worker still on the way, it alerts admins
and keeps the booking active. See `V20261228150000__workflow_expiration.sql`.

## Completion and settlement

The worker submits a report: work summary (20–2000), notes, warranty, and up to 6 before and 6
after photos (JPEG/PNG/WebP ≤ 5 MB, re-encoded without metadata, stored privately under
`booking-photos`). The report snapshots the approved price. The customer confirms (→
`AWAITING_PAYMENT`) or reports an unresolved issue (→ `IN_PROGRESS`, report `ISSUE_REPORTED`).

On confirmation the booking fixes `final_labor_cost`, `final_material_cost`, `final_total`,
`payable_amount`, `commission_amount` (10 % — the preserved rate — of the approved labor only,
rounded half up) and `worker_proceeds`, and sets `payment_status = PENDING`; the finance module
then issues the invoice (see [Financial system](finance.md)). Terminations with a fee set `inspection_fee_charged` and `PENDING`; other
closures set `NOT_REQUIRED`.

## Privacy and authorization

- Customers reach bookings only through their own requests; workers only their own bookings
  (others get 404). Unavailable workers keep managing existing bookings; workers whose approval is
  revoked lose all worker endpoints (existing security rule).
- The worker sees the exact address and phone until the booking is cancelled; after that only the
  ward and province. Customers never see commission fields.
- Photos are served only to the owner and the assigned worker with `no-store`, `nosniff` and a
  sandbox CSP.
- Every change locks the request row, then the booking row (pessimistic locks), then — for
  schedule checks — the worker profile, so concurrent actions are serialized.

## Tin nhắn dịch vụ và thông báo

Xem [API, WebSocket và chính sách lưu giữ tin nhắn](chat-and-notifications.md) để biết quyền
truy cập, trạng thái cuộc trò chuyện và các sự kiện gửi thông báo.

## API

Customer (`/api/v1/customer`):

| Method and path | Body | Notes |
| --- | --- | --- |
| `GET /service-requests/{requestId}/bookings` | — | all bookings of an own request, newest first |
| `GET /bookings/{id}` | — | customer view |
| `POST /bookings/{id}/cancel` · `/no-show` · `/decline` · `/dispute` | `{reason}` | |
| `POST /bookings/{id}/adjustments/{aid}/approve` | — | |
| `POST /bookings/{id}/adjustments/{aid}/reject` | `{note?}` | |
| `POST /bookings/{id}/reschedules` | `{date, time, reason}` | |
| `POST /bookings/{id}/reschedules/{rid}/accept` · `/withdraw` | — | |
| `POST /bookings/{id}/reschedules/{rid}/reject` | `{note?}` | |
| `POST /bookings/{id}/completion/confirm` | — | → `AWAITING_PAYMENT` |
| `POST /bookings/{id}/completion/report-issue` | `{reason}` | → `IN_PROGRESS` |
| `GET /bookings/{id}/photos/{photoId}` | — | private photo |
| `POST /service-requests/{id}/reopen` | optional `{preferredAt}` (Vietnam local datetime), otherwise flexible | after `WORKER_CANCELLED` or `EXPIRED` |

Worker (`/api/v1/worker/bookings`):

| Method and path | Body | Notes |
| --- | --- | --- |
| `GET /` | `scope` (`UPCOMING`/`ACTIVE`/`HISTORY`/`ALL`), `status` (repeatable), `q`, `from`, `to` (≤ 62 days), `page`, `size` (≤ 100) | upcoming/active soonest first, history latest first |
| `GET /overview` | — | counts: upcoming, active, history, today |
| `GET /{id}` | — | worker view with contact, earnings and actions |
| `POST /{id}/depart` · `/arrive` · `/start` | — | |
| `POST /{id}/adjustments` | `{laborCost, materialCost, reason}` | |
| `POST /{id}/adjustments/{aid}/withdraw` | — | |
| `POST /{id}/reschedules` and `/{rid}/accept` · `/reject` · `/withdraw` | as for customers | |
| `POST /{id}/completion` | multipart `data` + `beforePhotos` + `afterPhotos` | |
| `POST /{id}/cancel` · `/no-show` · `/dispute` | `{reason}` | |
| `POST /{id}/terminate` | `{type: UNABLE_TO_REPAIR \| ADJUSTMENT_REJECTED, reason}` | |
| `GET /{id}/photos/{photoId}` | — | private photo |

Errors: 404 `NOT_FOUND`; 409 `BOOKING_STATUS_CONFLICT`, `BOOKING_SCHEDULE_CONFLICT`,
`BOOKING_ADJUSTMENT_PENDING`, `BOOKING_RESCHEDULE_PENDING`, `BOOKING_ACTION_TOO_EARLY`; 400
`VALIDATION_ERROR` with `fieldErrors`.

## Frontend

- `/customer/requests/:id` (unchanged route, "Yêu cầu của tôi"): before acceptance it shows the
  received quotations and comparison. Once a booking exists it becomes the tracker: status and
  next step, appointment, progress timeline, worker profile and phone, approved price and
  adjustments, decisions waiting for the customer (price, appointment, completion), repair
  results with photos, the settlement and payment status, and other actions (reschedule, cancel,
  no-show, decline, dispute). Quotations, the original request, earlier bookings and the request
  history move into collapsible sections. After a worker cancellation it offers "Mở lại yêu cầu".
- `/customer/requests`: status groups Tất cả · Đang nhận báo giá · Đã đặt lịch · Đang thực hiện ·
  Chờ thanh toán · Đã kết thúc; cards show the booking status, the appointment and a "Cần bạn phản
  hồi" marker.
- `/worker/bookings` ("Lịch hẹn" in the worker menu): counts, Sắp tới / Đang thực hiện / Lịch sử,
  search and status filter, list or month calendar.
- `/worker/bookings/:id`: mobile-first, one primary action per status in a sticky bottom bar on
  small screens (Bắt đầu di chuyển → Đã đến nơi → Bắt đầu sửa chữa → Gửi kết quả sửa chữa),
  adjustment and completion forms, appointment changes and the other actions; customer contact,
  original approach and earnings breakdown.

## Data model

| Table | Purpose |
| --- | --- |
| `bookings` | the aggregate: snapshots, current price, milestones, closure, settlement |
| `booking_events` | history of every action with actor and role |
| `booking_adjustments` | every price proposal with previous and proposed amounts |
| `booking_reschedules` | every appointment proposal and response |
| `booking_completion_reports` | reports with the price snapshot and customer feedback |
| `booking_completion_photos` | private photo metadata (`storage_key`, phase, type, size) |

Migrations: `V20261205100000__create_bookings_tables.sql` (also widens
`ck_service_requests_status` and `ck_quotations_closed_reason`) and
`V20261205100100__backfill_bookings_for_assigned_requests.sql`.

## Related modules and limitations

See [administration](admin.md), [communication](chat-and-notifications.md), [finance](finance.md)
and [reviews](reviews.md). Arrival uses an in-person code. GPS is optional for navigation.
No-show reports are manual. The worker calendar loads at most 100 bookings per month.
