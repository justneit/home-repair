# Homivo service requests

Customers publish repair requests for free. This document covers creating, viewing, editing and
cancelling requests. Job discovery, quotations and accepting a worker are described in
[quotations.md](quotations.md). Accepted quotations create [bookings](bookings.md).

## Frontend routes

| Route | Access | Purpose |
| --- | --- | --- |
| `/customer/requests/new` | Public (publishing requires a customer) | Three-step form: needs → location & time → review |
| `/customer/requests` | CUSTOMER | Own requests: search, status filter, pagination |
| `/customer/requests/:id` | CUSTOMER (owner) | Details, received quotations, attachments, address, schedule, budget, history, cancel |
| `/customer/requests/:id/edit` | CUSTOMER (owner, OPEN without active quotations) | Same form, prefilled |

- `?category=<id>` preselects a service. Homepage hero form, category cards, `/services` and the
  final landing CTA link here.
- **Guests** can complete step 1. "Tiếp tục" then asks them to sign in or register; the draft is
  kept and they return to step 2 (`LoginLocationState.from`; `/customer/requests/new`,
  `/customer/requests/:id` and `/customer/requests/:id/edit` are allowed post-login destinations).
- **Drafts** (`features/service-requests/lib/draft.ts`): text fields live in `sessionStorage`
  (this tab only). Selected files live in memory, so they survive in-app navigation and sign-in but
  not a page reload (the form then asks the customer to pick them again).
- **Addresses**: the default saved address is preselected. "Dùng địa chỉ khác" opens the existing
  address form; the new address is saved to the address book and selected.
- **Duplicates**: each draft has a random `clientRequestId`; the submit button has a synchronous
  guard and the API is idempotent per `clientRequestId`.

## Duplicate submissions and expiry

A retry with the same `clientRequestId` returns the original request. Create, edit and reopen
also check the customer's other live `OPEN`, `ASSIGNED` and `IN_PROGRESS` requests under a customer lock.
Matching category, province, ward, street address, title and description return HTTP 409
`SERVICE_REQUEST_DUPLICATE` with `fieldErrors.existingRequestId`. Text comparison normalizes Unicode,
case, whitespace and trailing periods, question marks and exclamation marks. Budget and schedule
changes alone do not distinguish two jobs.

Open request details include `expiresAt`. ASAP expires after 24 hours and FLEXIBLE after 7 days
from the latest publication, edit or reopening. TODAY ends at the next local midnight and SPECIFIC
at the requested time in Vietnam. Each minute the scheduler marks overdue open requests
`EXPIRED`, closes pending quotes and notifies the customer. The customer can reopen the same
request with a new time or a flexible schedule. Previous quotes remain closed.

## API

All paths are relative to `/api/v1/customer/service-requests` and require a CUSTOMER bearer
token (covered by the existing `/api/v1/customer/**` rule). The owner comes from the token;
other customers' requests return `404`.

| Method and path | Request | Success |
| --- | --- | --- |
| `GET /` | `status` (repeatable, any `ServiceRequestStatus`), `q`, `page` (0-based), `size` (≤ 50, default 10) | `200` `PageResponse` of summaries, newest first; each has `progress` (latest booking status, appointment, `actionRequired`) or `null` |
| `POST /` | multipart: JSON part `data` + optional `attachments` | `201` detail; `200` with the existing request if `clientRequestId` was already used |
| `GET /{id}` | — | `200` detail including `attachments` and `events` |
| `PUT /{id}` | multipart: JSON part `data` + optional new `attachments` | `200` detail; `409 SERVICE_REQUEST_STATUS_CONFLICT` if not OPEN, `409 SERVICE_REQUEST_HAS_ACTIVE_QUOTATIONS` while quotations are active |
| `POST /{id}/cancel` | `{"reason": "…"}` (5–500 chars) | `200` detail, active quotations are closed; `409` unless `OPEN` or `WORKER_CANCELLED` (booked requests are cancelled through the booking) |
| `POST /{id}/reopen` | optional `{preferredAt}` (Vietnam local datetime), otherwise flexible | `200` detail; `WORKER_CANCELLED | EXPIRED → OPEN` (`reopenable` in the detail); `409` otherwise |
| `GET /{id}/attachments/{attachmentId}` | — | file bytes, `no-store`, `nosniff`, sandbox CSP |

`data`:

```json
{
  "clientRequestId": "3f1c8f9e-2b7a-4d1e-9a51-0c6b2f3d4e5a",
  "categoryId": 2,
  "title": "Vòi nước bị rò rỉ",
  "description": "Vòi nước ở bồn rửa chén nhỏ giọt liên tục từ hôm qua.",
  "addressId": 5,
  "scheduleType": "SPECIFIC",
  "preferredDate": "2026-12-10",
  "preferredTime": "09:30",
  "estimatedBudget": 500000,
  "removedAttachmentIds": []
}
```

Server validation:

- `clientRequestId` (UUID) and `addressId` are required when creating. When updating,
  `addressId: null` keeps the current address snapshot; `removedAttachmentIds` must belong to the
  request.
- `categoryId` must be an active category (an inactive one is accepted only if the request already
  uses it). Title 5–120 chars, description 20–2000 chars.
- `scheduleType`: `ASAP`, `TODAY` (the server stores today's date), `SPECIFIC` (date and time
  required, in the future, at most 60 days ahead) or `FLEXIBLE`. Dates and times are Vietnam local
  time (`Asia/Ho_Chi_Minh`).
- `estimatedBudget` is optional, 10,000–500,000,000 VND. It is a reference only, never a price.
- Attachments: at most 6 per request, at most 1 video. Photos JPEG/PNG/WebP up to
  `APP_STORAGE_MAX_FILE_SIZE` (5 MB); videos MP4/MOV/WebM up to
  `APP_SERVICE_REQUEST_MAX_VIDEO_SIZE` (20 MB). Formats are detected from the file content.
  Photos are re-encoded without metadata (e.g. GPS). Videos are stored unchanged. All files are
  stored privately and served only to the owner.

Errors use the standard `ErrorResponse`; `VALIDATION_ERROR` `fieldErrors` name the fields
(`attachments` for file problems).

## Data model

Migration `V20261204170000__create_service_requests_tables.sql`:

- `service_requests`: owner, category, status, title, description, schedule, budget, and an
  **address/contact snapshot** (`contact_*`, `province_*`, `ward_*`, `street_address`,
  `address_notes`, plus `source_address_id`, set to NULL if the saved address is deleted).
  `uk_service_requests_client_request (customer_id, client_request_id)` makes publishing
  idempotent. `idx_service_requests_matching (status, service_category_id, province_code,
  ward_code)` supports future matching against worker categories and `worker_service_areas`.
- `service_request_attachments`: private file metadata (`media_type` IMAGE/VIDEO).
- `service_request_events`: append-only history (`CREATED`, `UPDATED`, `CANCELLED`,
  `WORKER_ASSIGNED`, with from/to status, note, actor).

Migration `V20261204180000__create_quotations_tables.sql` adds the `ASSIGNED` status,
`active_quotation_count`, `assigned_worker_profile_id`, `accepted_quotation_id` and `assigned_at`
(see [quotations.md](quotations.md)).

Requests are never deleted; cancellation keeps the record, the reason and the history.

## Status model and extension points

`ServiceRequestStatus` holds statuses and allowed transitions: `OPEN → ASSIGNED | CANCELLED | EXPIRED`;
`ASSIGNED → IN_PROGRESS | CANCELLED | WORKER_CANCELLED`; `IN_PROGRESS → AWAITING_PAYMENT |
CANCELLED | WORKER_CANCELLED | TERMINATED | DISPUTED`; `AWAITING_PAYMENT → COMPLETED`;
`WORKER_CANCELLED → OPEN | CANCELLED`, `EXPIRED → OPEN`. After acceptance the request mirrors its booking
(`ServiceRequest.syncWithBooking`, see [bookings](bookings.md)); `reopen` returns an expired or worker-cancelled request to `OPEN`. `ServiceRequest` changes status only through its domain methods (`cancel`,
`assignWorker`), which validate the transition and record a history event. The detail response's
`editable` is false while quotations are active; `cancellable` is true while the request is `OPEN`
or `WORKER_CANCELLED`; `reopenable` is true for `WORKER_CANCELLED` or `EXPIRED`.
Cancelling publishes `ServiceRequestCancelled` synchronously so the quotation module closes active
quotations in the same transaction. Later modules (bookings, execution, completion):

1. Add statuses and transitions to `ServiceRequestStatus`, and replace
   `ck_service_requests_status` (and the event columns if needed) in a new migration.
2. Add domain methods on `ServiceRequest` and new `ServiceRequestAction` values.
3. Expose worker-facing views as **new DTOs** that omit `contact_*`, `street_address` and
   `address_notes` (show only category, province/ward, schedule, budget and description) until the
   worker is selected, as `com.homerepair.quotation.dto.JobResponses` does. Never reuse the owner
   `Detail` response for workers.

## Known limitations

- Videos are not transcoded or stripped of metadata (they may contain location data) and are only
  checked for a plausible container header. They are served from memory with no range requests.
- Selected files of a guest draft are lost on a full page reload (the form says so).
- Drafts are per browser tab (`sessionStorage`) and are not removed on logout.
- Search uses `LIKE` on title and description (case- and accent-insensitive by collation), which
  is fine for per-customer lists. It is not full-text search.
