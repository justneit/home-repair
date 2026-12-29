# Homivo job discovery and quotations

Approved workers discover open requests that match them and send quotations. Customers compare
the quotations on their request page and accept one. This creates a [booking](bookings.md).
A quotation becomes unavailable (`EXPIRED`) 48 hours after its last revision or when less than
30 minutes remain before the appointment. The minute job closes the quote with reason
`EXPIRED` and releases its active slot. The worker can submit a new quote on a live request.
When the request expires, all remaining active quotes close with reason `REQUEST_EXPIRED`.
The parties can use chat to arrange a new time. Leave at least 15 minutes between appointments.

Backend module: `com.homerepair.quotation`. Frontend feature: `src/features/quotations/`.

## Matching rules

`WorkerEligibility` decides, in Java and in the discovery query (`JobRepository.discover`). A
worker may discover and quote a request when **all** of these hold:

- the account is `ACTIVE` and the session is current;
- the verification is effectively `APPROVED` (an approved application exists);
- availability is `AVAILABLE`;
- the request is `OPEN`;
- the request's category is **active** and belongs to the approved application's categories;
- one of the worker's structured service areas (`worker_service_areas`) has the request's
  `province_code` and either the same `ward_code` or an empty ward code (whole province).

Historical free-text service areas never match. `GET /api/v1/worker/jobs/eligibility` returns the
blocking `issues` (`UNAVAILABLE`, `NO_SERVICE_AREAS`, `NO_CATEGORIES`, …) so the UI can explain an
empty list.

A worker keeps access to requests they have quoted (any quotation status), also after becoming
unavailable or after the request was assigned or cancelled. Everything else returns `404`.

## Privacy

Worker views (`JobResponses`, `QuotationResponses.RequestInfo`) contain title, description,
category, province/ward names, schedule, budget, attachment counts and the number of active
quotations. They never contain the customer's name, phone, street address, address notes, user id
or the attachments' original file names.

- Photos are served to matching workers from `GET /api/v1/worker/jobs/{id}/attachments/{aid}`
  (re-encoded without metadata at upload, `no-store`, generic file name).
- Videos are stored unchanged and may contain location metadata, so they are listed and served
  **only to the assigned worker**; others see `hiddenVideoCount`.
- Exact contact and address (`customerContact`) are returned only to the worker whose quotation
  was accepted (job detail and quotation detail).
- Customers see quotation prices, appointment, approach, notes and real worker data (name and
  experience from the effective approval, verification, availability, photo flag). Public profiles include
  [ratings and review counts](reviews.md). Commission data is worker-only.

## Pricing

Amounts are whole VND. `estimatedTotal = laborCost + materialCost`. The inspection fee (optional)
applies only if the customer declines the repair and is not part of the total.

Commission on a quotation is an **estimate**: `round_half_up(laborCost × rate)`, materials excluded.
The rate is the current finance policy (`finance_policies`, default 10 %, changed by admins) and is
stored per quotation in basis points (`commission_rate_bps`) together with `commission_amount` and
`worker_proceeds`, so later policy changes do not alter existing quotations. The commission is
collected only when the booking is paid (see [Financial system](finance.md)); a worker over the debt
limit or with overdue debt cannot submit or update quotations. The frontend previews the same calculation; the server stores the
authoritative values.

Validation: labor 10,000–500,000,000; materials 0–500,000,000 (default 0); inspection fee
0–5,000,000; approach 20–2000 chars; notes ≤ 1000; appointment (Vietnam local date/time) in the
future and at most 60 days ahead; duration 15–10,080 minutes in steps of 15.

## Status model

Quotation (`QuotationStatus`):

| Status | Meaning | Allowed actions |
| --- | --- | --- |
| `SUBMITTED` | Active, waiting for the customer | worker edits (revision + 1) or withdraws; customer accepts |
| `WITHDRAWN` | Withdrawn by the worker | none (the worker may send a new quotation while the request is open) |
| `ACCEPTED` | Chosen by the customer; frozen snapshot | none |
| `CLOSED` | `closedReason` `ANOTHER_ACCEPTED`, `REQUEST_CANCELLED` or `BOOKING_CANCELLED` (the worker cancelled the booking and the customer reopened the request) | none |

Service request (`ServiceRequestStatus`): `OPEN → ASSIGNED` (quotation accepted) and
`OPEN → CANCELLED`. The later statuses follow the booking; see [bookings](bookings.md).

Business rules:

- One active (`SUBMITTED`) quotation per worker and request (409 `QUOTATION_ALREADY_SUBMITTED`),
  also enforced by `uk_quotations_active_worker`.
- While a request has active quotations (`service_requests.active_quotation_count > 0`) the
  customer cannot edit it (409 `SERVICE_REQUEST_HAS_ACTIVE_QUOTATIONS`, `editable: false`); they
  can cancel it (`cancellable: true`) and publish a new one.
- Cancelling an open request closes its active quotations (`REQUEST_CANCELLED`) in the same
  transaction (`ServiceRequestCancelled` event → `QuotationCancellationListener`).
- Accepted quotations cannot be edited or withdrawn (409 `QUOTATION_STATUS_CONFLICT`).

### Acceptance

`CustomerQuotationService.accept` runs in one transaction and locks, in this order: customer →
request → the request's active quotations → the worker profile. It then:

1. requires the request to be `OPEN` (a second acceptance gets 409
   `SERVICE_REQUEST_STATUS_CONFLICT`);
2. requires the quotation to be active and its `revision` to equal the revision the customer
   reviewed (409 `QUOTATION_CHANGED` otherwise);
3. revalidates the worker: active account, effective approval, `AVAILABLE`, category in the
   approved application (may have been deactivated since), area still covered (409
   `QUOTATION_WORKER_INELIGIBLE` otherwise);
4. closes all competing active quotations (`ANOTHER_ACCEPTED`), marks the chosen one `ACCEPTED`,
   and sets the request to `ASSIGNED` with `assigned_worker_profile_id`, `accepted_quotation_id`
   and `assigned_at`, recording `WORKER_ASSIGNED` in the request history;
5. publishes `QuotationAccepted`, on which the booking module creates the confirmed booking in the
   same transaction (409 `BOOKING_SCHEDULE_CONFLICT` and a full rollback if the appointment now
   overlaps another booking of the worker). See [bookings](bookings.md).

Every worker-side change also locks the request row first and reads the quotation with a locking
read, so submissions, edits, withdrawals, acceptance and cancellation of one request are
serialized. `uk_quotations_accepted_request` guarantees at most one accepted quotation per request.

No payment or deposit is requested at any point.

## Tin nhắn dịch vụ và thông báo

Xem [API, WebSocket và chính sách lưu giữ tin nhắn](chat-and-notifications.md) để biết quyền
truy cập, trạng thái cuộc trò chuyện và các sự kiện gửi thông báo.

## API

All worker paths require an approved WORKER (`/api/v1/worker/**` rule); customer paths require a
CUSTOMER (`/api/v1/customer/**`). Errors use the standard `ErrorResponse`.

### Worker: jobs (`/api/v1/worker/jobs`)

| Method and path | Request | Success |
| --- | --- | --- |
| `GET /eligibility` | — | `200` `{eligible, availability, categories, serviceAreas, issues}` |
| `GET /` | `q`, `categoryId`, `scheduleType`, `provinceCode`, `quoted` (`ALL`/`QUOTED`/`NOT_QUOTED`), `sort` (`RECOMMENDED`/`NEWEST`/`BUDGET_DESC`/`FEWEST_QUOTATIONS`), `page`, `size` (≤ 50) | `200` `PageResponse<JobSummary>` (empty while not eligible) |
| `GET /{id}` | — | `200` `JobDetail` with `canQuote`, `quoteBlockedReason`, `myQuotation`, `assignedToMe`, `customerContact` (assigned worker only) |
| `GET /{id}/attachments/{attachmentId}` | — | photo bytes (videos only for the assigned worker) |
| `POST /{id}/quotations` | `QuotationForm` | `201` `WorkerDetail`; `403 WORKER_UNAVAILABLE`; `404` if not matching; `409` |

`QuotationForm`:

```json
{
  "laborCost": 350000,
  "materialCost": 120000,
  "inspectionFee": 50000,
  "approach": "Thay ron cao su và siết lại đầu nối, kiểm tra rò rỉ sau khi lắp.",
  "appointmentDate": "2026-12-10",
  "appointmentTime": "09:00",
  "estimatedDurationMinutes": 90,
  "notes": "Mang sẵn vật tư thay thế."
}
```

### Worker: quotations (`/api/v1/worker/quotations`)

| Method and path | Request | Success |
| --- | --- | --- |
| `GET /` | `status`, `page`, `size` | `200` `PageResponse<WorkerSummary>`, most recently changed first |
| `GET /pricing` | — | `200` `{commissionRate, commissionBase: "LABOR"}` |
| `GET /{id}` | — | `200` `WorkerDetail` with `price`, `commission`, `appointment`, `request`, `events` (content snapshot per entry), `customerContact` (accepted only) |
| `PUT /{id}` | `QuotationForm` | `200`; `409 QUOTATION_STATUS_CONFLICT` / `SERVICE_REQUEST_STATUS_CONFLICT` |
| `POST /{id}/withdraw` | optional `{"reason": "…"}` (≤ 500) | `200`; `409 QUOTATION_STATUS_CONFLICT` |

Quotations of other workers return `404`.

### Customer (`/api/v1/customer/service-requests/{requestId}/quotations`)

| Method and path | Request | Success |
| --- | --- | --- |
| `GET /` | `sort` (`RECOMMENDED`/`RATING`/`EXPERIENCE`/`DISTANCE`/`PRICE`/`APPOINTMENT`/`NEWEST`) | `200` array of `CustomerView` (accepted first, then active, then closed; withdrawn hidden) with `acceptable` and `unavailableReason` |
| `POST /{quotationId}/accept` | `{"revision": 2}` | `200` accepted `CustomerView`; `409` codes above |

Other customers' requests return `404`. The worker's public profile is
`GET /api/v1/workers/{profileId}` (existing).

The owner request detail (`GET /api/v1/customer/service-requests/{id}`) now also returns
`editable`, `cancellable`, `activeQuotationCount`, `assignedWorkerProfileId`,
`acceptedQuotationId` and `assignedAt`; summaries include `activeQuotationCount`.

## Frontend

| Route | Access | Purpose |
| --- | --- | --- |
| `/worker/jobs` | Approved WORKER | Job cards, search, service/schedule/quoted filters, sorting, pagination (URL state), eligibility notice |
| `/worker/jobs/:id` | Approved WORKER | Request details, photos, approximate location, quotation form with live price and commission preview |
| `/worker/quotations` | Approved WORKER | Own quotations with status filter |
| `/worker/quotations/:id` | Approved WORKER | Details, edit, withdraw, history, customer contact after acceptance |
| `/customer/requests/:id` | CUSTOMER (owner) | "Báo giá đã nhận" section: compare, sort, view worker profile, accept with confirmation |

Worker navigation gains "Tìm việc" and "Báo giá của tôi". The customer request list shows the
number of new quotations and an "Đã chọn thợ" filter.

## Data model

Migration `V20261204180000__create_quotations_tables.sql`:

- `service_requests`: status check now allows `ASSIGNED`; new `active_quotation_count`,
  `assigned_worker_profile_id` (FK `worker_profiles`), `accepted_quotation_id` (FK `quotations`),
  `assigned_at`.
- `quotations`: request, worker, status, closed reason, revision, prices, commission estimate,
  approach, appointment, duration, notes, withdrawal reason and timestamps. Generated columns
  `active_worker_profile_id` and `accepted_request_id` back the two unique keys. Check constraints
  keep the total and proceeds consistent.
- `quotation_events`: append-only history with a full content snapshot per entry.

Quotations and their history are never deleted.

## Integration points for later modules

- **Booking / execution:** implemented in [bookings](bookings.md). The accepted quotation stays
  immutable; on-site price changes are `booking_adjustments` that need customer approval.
- **Commission collection / balances:** use the stored `commission_rate_bps`, `commission_amount`
  and `worker_proceeds` as the agreed estimate.
- **Reviews / statistics:** see [worker matching](worker-matching.md) for scoring and sorting.

## Known limitations

- Quotations whose appointment overlaps one of the worker's bookings cannot be submitted or
  accepted (`SCHEDULE_CONFLICT`); the worker must pick another time.
- Job search uses `LIKE` on title and description. Service area coverage remains mandatory even when distance is available.
- A worker whose verification is revoked loses access to all worker endpoints, including their
  existing quotations (the existing `/api/v1/worker/**` rule); their active quotations stay
  visible to the customer but cannot be accepted.
