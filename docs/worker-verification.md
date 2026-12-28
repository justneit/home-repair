# Worker Registration, Verification and Service Categories

How workers register with identity documents, how administrators review them, and how service
categories are managed. Matches `backend/src/main/java/com/homerepair/{worker,servicecategory,storage}`
and `frontend/src/features/{worker-verification,service-categories}`.

## Overview

- **Customers** register exactly as before (`POST /api/v1/auth/register`, role `CUSTOMER`).
- **Workers** register with a 4-step form that also creates a **verification application** with
  identity documents (`POST /api/v1/auth/register/worker`). The plain endpoint refuses `WORKER`, so
  verification cannot be bypassed.
- **Account status** (`users.status`: `ACTIVE`/`INACTIVE`/`SUSPENDED`) and **verification status**
  (`worker_profiles.verification_status`) are independent. An `ACTIVE` worker can always log in.
- Only **`APPROVED`** workers may use service-provider functions (`/api/v1/worker/**` except
  verification and [profile management](worker-profile.md)). Effective approval is checked against the
  database on every request, so approval and revocation take effect immediately.
- An administrator takes every decision. An optional [automated identity check](#automated-identity-check-ekyc)
  (OCR, liveness, face match through VNPT eKYC) advises them.

## Verification statuses

| Status | Meaning | Worker may submit? |
| --- | --- | --- |
| `UNVERIFIED` | No application yet (workers registered before this feature) | Yes |
| `PENDING` | Awaiting administrator review | No |
| `APPROVED` | Authorized to provide services | Yes, while no revision is pending |
| `REJECTED` | Application rejected (reason shown to the worker) | Yes (corrected resubmission) |
| `REVOKED` | A previous approval was withdrawn (reason shown) | Yes |

Allowed transitions (anything else → `409 VERIFICATION_STATUS_CONFLICT`):

```text
UNVERIFIED ──submit──► PENDING ──approve──► APPROVED ──revoke──► REVOKED
                 ▲        │                                          │
                 │        └──reject──► REJECTED                      │
                 └──────── submit (new application) ◄────────────────┘
```

- An approved worker can submit a revision. The latest application records the review status,
  while the effective approved application continues to govern public identity and service permissions.
- Approve and reject target the latest pending application. Revoke targets the effective approved
  application, including while a revision is pending. The pending revision still needs an explicit
  admin decision.
- Every status change locks the worker's `worker_profiles` row (`SELECT … FOR UPDATE`), so two
  administrators (or an administrator and a resubmission) cannot both succeed.
- Reject and revoke require a reason (5–1000 characters).

## Workflows

### Worker registration (frontend `/become-worker` → "Trở thành thợ")

1. **Account**: full name, email, phone, password + confirmation. Leaving this step emails a
   6-digit code that must be entered before step 2 (see
   [email-and-google-login.md](email-and-google-login.md)); the resulting token is sent with the
   final submission.
2. **Professional**: service categories (loaded from the API, multiple), years of experience
   (0–60), introduction (30–2000 chars), service areas (1–10 provinces or wards).
   Search accepts Vietnamese with or without diacritics. The form sends the exact catalogue
   labels in `serviceAreas`, preserving the existing string-array contract. On approval, if the
   profile has no structured areas, exact matches populate `worker_service_areas` for job matching.
   A province covers all its wards. Unmatched legacy text stays on the application only.
3. **Identity**: date of birth (≥ 18 years, Vietnam time), residential address, profile photo,
   CCCD front, CCCD back (required, JPEG/PNG/WEBP), a face photo taken by camera while eKYC is enabled or
   else an uploaded portrait photo (required), certificates (optional, up to 5,
   JPEG/PNG/WEBP/PDF). Max 5 MB per file.
4. **Review and submit**: summary with edit links, mandatory consent to identity-document
   processing, then one multipart request.

The backend validates everything **before** writing anything, then creates the account
(`ACTIVE`), the worker profile, the application (`PENDING`), the document rows, the stored files
and a `SUBMITTED` history entry in **one transaction**. If anything fails, the transaction rolls
back and the files written so far are deleted (`FileStorageService` registers an
after-rollback cleanup), so no partial account or orphaned file remains.

On success the frontend goes to `/login` with a "pending review" message.

### Worker after login

- Login and `/auth/me` return `workerVerificationStatus` in the user object (only for workers).
- `RequireApprovedWorker` sends non-approved workers from `/worker` to `/worker/verification`.
- `/worker/verification` shows status, reason (rejected/revoked), the submitted application with
  its documents, and the history. While the latest application is `PENDING` it refreshes every 30 s; when the status changes
  it updates the in-memory session so the route guards follow without a new login.
- If an approved worker's approval is revoked during a session, the next approved-only API call
  returns `403 WORKER_VERIFICATION_REQUIRED`; the frontend reloads `/auth/me` and redirects.

### Correction and resubmission

Allowed whenever there is no pending application. The form is prefilled from the previous
application. For a resubmission, image parts that are not uploaded **keep the previous file**, and
if no certificates are uploaded the previous certificates are kept. Each resubmission creates a new
application row. Earlier applications remain in history, and only the effective approval can be
revoked. The account name follows the newly approved application. The phone number is managed in
[the worker profile](worker-profile.md).

A legacy `UNVERIFIED` worker has no previous files, so all required images must be uploaded.

### Administrator review (`/admin/worker-verifications`)

- Default filter `PENDING` shows the latest pending applications (oldest first). The `APPROVED`
  filter shows the applications that currently grant approval. Filter by category and search by
  name/email/phone (accent- and case-insensitive). Filters are kept in the URL.
- Detail page: account info, submitted personal and professional data, documents (loaded through
  the authenticated admin endpoint), previous applications, full history with acting users.
- Actions with confirmation: approve, reject (reason), revoke (reason). The reviewing admin and
  timestamp are stored on the application and in the history.

### Service categories (`/admin/service-categories`)

Admins create, edit (name, description, display order), activate and deactivate categories.
Categories are never deleted: deactivated ones disappear from the public list and from new
applications but stay attached to existing applications. Names are unique (case- and
accent-insensitive, following the column collation). The initial eight categories are seeded by a
migration.

## Automated identity check (eKYC)

Package `com.homerepair.worker.ekyc`. While it is enabled, an application also needs a face photo
(part `facePhoto`, JPEG/PNG/WEBP, max 5 MB), taken with the camera in the form. The two card sides can be
taken with the camera or uploaded.

1. Submitting creates a `QUEUED` row in `worker_ekyc_checks` in the same transaction. A background job
   (every 10 s) runs the check, so a provider outage never blocks a submission.
2. The three images are uploaded to VNPT (`/file-service/v1/addFile`). VNPT then reads both sides of the card
   (`/ai/v1/ocr/id`), checks that the front is a physical card (`/ai/v1/card/liveness`), compares the face photo
   with the front (`/ai/v1/face/compare`) and checks that it shows a live person (`/ai/v1/face/liveness`).
   That is 3 uploads and 4 checks per attempt; how they count against the quota depends on the VNPT plan.
3. The result is compared with the declared data (case and diacritics are ignored in names):

| Outcome | Reasons |
| --- | --- |
| `FAIL` | not a live person, not a physical card, face mismatch, expired card, identity number used by another worker |
| `REVIEW` | name or date of birth differs, card/photo unreadable, signs of an edited or copied card, sides do not match, low OCR confidence, expiry or authenticity unknown |
| `PASS` | none of the above |

4. Admins see the result on the detail page. Approving without a `PASS` (also while the check is
   unfinished or `FAILED`) needs a reason, which is stored in the history and audit log and is never shown
   to the worker. Workers only see that a check is running. Applications without a check are approved as
   before.

Outages are retried up to 3 times, then the check is `FAILED`; an admin can run it again. An early decision
cancels an unfinished check. `APP_EKYC_MAX_CHECKS_PER_DAY` limits the applications checked per 24 hours.

| `APP_EKYC_MODE` | Behaviour |
| --- | --- |
| `auto` (default) | VNPT if any `VNPT_EKYC_*` credential is set (then all three are required). Otherwise simulated results in the `dev` profile, off elsewhere |
| `vnpt` / `mock` / `off` | Forced. `mock` looks at no image; never use it in production |

Credentials come from "Quản lý token" in the VNPT eKYC dashboard: `VNPT_EKYC_TOKEN_ID`, `VNPT_EKYC_TOKEN_KEY` and
`VNPT_EKYC_ACCESS_TOKEN`. **The access token expires after 8 hours** and is not renewed automatically: the
documentation we have does not describe how. With an expired token checks end as `FAILED`; set a new token,
restart the backend and use "Chạy lại kiểm tra".

With VNPT, `EKYC_ID_HASH_SECRET` (at least 32 characters, `openssl rand -hex 32`) is required: only an HMAC of
the identity number and its last 4 digits are stored. Changing the secret breaks duplicate detection.
`APP_EKYC_MOCK_OUTCOME` (`PASS`, `REVIEW`, `FAIL`) selects the simulated result in dev.

The camera needs HTTPS (or `http://localhost`). The consent text names VNPT eKYC. Limits: the chip of the card
is not read and nothing is compared with the police database; a modified client can upload a prepared
photo, which only the liveness check can detect. Liveness from one photo is weaker than from a video.

## API

All errors use the standard `ErrorResponse`. Multipart requests send a JSON part named `data`
(`Content-Type: application/json`) plus the file parts `profilePhoto`, `idCardFront`, `idCardBack`,
`facePhoto` (while eKYC is enabled, then `portrait` is ignored) or else `portrait`, and repeated `certificates`.

| Method & path | Access | Purpose |
| --- | --- | --- |
| `GET /api/v1/service-areas` | Public | Province and ward catalogue for registration (provinceCode, wardCode, name) |
| `GET /api/v1/service-categories` | Public | Active categories in display order |
| `POST /api/v1/auth/register/worker` | Public, trusted `Origin` | Register worker + first application (201) |
| `GET /api/v1/auth/register/worker/requirements` | Public | Whether a face photo is required |
| `GET /api/v1/worker/verification` | WORKER (any status) | Status, `canSubmit`, current application, history |
| `POST /api/v1/worker/verification/applications` | WORKER (any status) | Submit/resubmit (multipart) |
| `GET /api/v1/worker/verification/documents/{id}` | WORKER, owner only | Own document (404 for others' documents) |
| `GET /api/v1/worker/profile` | WORKER, **APPROVED** | Professional profile |
| `GET /api/v1/admin/worker-verifications?status&q&categoryId&page&size` | ADMIN | Paged list |
| `GET /api/v1/admin/worker-verifications/{applicationId}` | ADMIN | Detail, allowed actions, history |
| `POST /api/v1/admin/worker-verifications/{applicationId}/approve` | ADMIN | Approve; `{ "reason": "…" }` required unless eKYC passed or was not run |
| `POST /api/v1/admin/worker-verifications/{applicationId}/ekyc/retry` | ADMIN | Run a `FAILED` check again |
| `POST /api/v1/admin/worker-verifications/{applicationId}/reject` | ADMIN | `{ "reason": "…" }` |
| `POST /api/v1/admin/worker-verifications/{applicationId}/revoke` | ADMIN | `{ "reason": "…" }` |
| `GET /api/v1/admin/worker-verifications/documents/{id}` | ADMIN | Any document |
| `GET /api/v1/admin/service-categories` | ADMIN | All categories |
| `POST /api/v1/admin/service-categories` | ADMIN | Create `{name, description, displayOrder}` |
| `PUT /api/v1/admin/service-categories/{id}` | ADMIN | Update |
| `POST /api/v1/admin/service-categories/{id}/activate` · `/deactivate` | ADMIN | Change state |

New error codes: `WORKER_VERIFICATION_REQUIRED` (403), `VERIFICATION_STATUS_CONFLICT` (409),
`SERVICE_CATEGORY_NAME_EXISTS` (409), `FILE_TOO_LARGE` (413). File problems are reported as
`400 VALIDATION_ERROR` with `fieldErrors` keyed by part name (e.g. `idCardFront`, `certificates[1]`).

Swagger UI (dev profile) documents all endpoints, including the multipart encoding.

## Database (Flyway)

| Migration | Content |
| --- | --- |
| `V20261204090000__create_service_categories_table.sql` | `service_categories` + the 8 initial categories |
| `V20261204090100__create_worker_verification_tables.sql` | `worker_profiles`, `worker_verification_applications`, `worker_application_categories`, `worker_application_service_areas`, `worker_verification_documents`, `worker_verification_events` |
| `V20261204090200__backfill_worker_profiles.sql` | One `UNVERIFIED` profile per existing WORKER account (accounts unchanged) |
| `V20261225100000__create_worker_ekyc_checks.sql` | `worker_ekyc_checks`, document type `FACE_VIDEO` (no longer collected) |
| `V20261226090000__use_vnpt_ekyc_with_face_photo.sql` | Provider `VNPT`, document type `FACE_PHOTO` |

- `worker_profiles`: one per worker (`user_id` unique), `verification_status`,
  `current_application_id`, `approved_application_id`, `approved_at`.
- `worker_verification_applications`: immutable snapshot of submitted data (name, date of birth,
  address, experience, introduction, consent time, submission time) plus review fields
  (`reviewed_by`, `reviewed_at`, `rejection_reason`, `revoked_by`, `revoked_at`,
  `revocation_reason`).
- `worker_verification_documents`: type, server-generated `storage_key`, sanitized original name,
  detected content type, size. A kept file is referenced by a new row of the new application.
- `worker_verification_events`: append-only history (`SUBMITTED`/`APPROVED`/`REJECTED`/`REVOKED`,
  from/to status, reason, actor, time).

## File storage and document security

- Files are stored on the local filesystem under `APP_STORAGE_ROOT` (default `storage`, relative to
  `backend/`; gitignored) as `worker-documents/<yyyy>/<MM>/<uuid>.<ext>`.
- The file type is detected from the **content** (magic bytes); the client's name and
  `Content-Type` are ignored. JPEG/PNG headers must parse to 100–12000 px per side (pixels are not
  decoded); WEBP and PDF structure is checked. Limit: `APP_STORAGE_MAX_FILE_SIZE` (default 5 MB) per
  file, 10 MB/40 MB hard multipart limits.
- Storage keys are generated by the server, validated against a strict pattern and must resolve
  inside the storage root (path traversal protection). Client file names never reach the
  filesystem.
- Original verification documents are served through the authenticated endpoints above,
  looked up by database id with an ownership check, with `Cache-Control: no-store, private`,
  `X-Content-Type-Options: nosniff` and a sandboxing `Content-Security-Policy`. The frontend fetches
  them with the bearer token and displays them via short-lived object URLs. The public profile photo
  endpoint serves only the effective approved profile photo, with metadata removed.
- Use **synthetic** documents for testing and demos. The automated tests generate placeholder
  images in memory.

| Variable | Default | Purpose |
| --- | --- | --- |
| `APP_STORAGE_ROOT` | `storage` | Upload directory (relative to `backend/`) |
| `APP_STORAGE_MAX_FILE_SIZE` | `5MB` | Max accepted size per uploaded file |

## Frontend routes

| Route | Access |
| --- | --- |
| `/register` | Guest customer registration |
| `/become-worker` | Guest worker registration with the 4-step wizard |
| `/worker/verification`, `/worker/profile` | WORKER, any verification status |
| `/workers/:id` | Public for active, approved workers |
| `/worker` | WORKER with `APPROVED` status (others are redirected to `/worker/verification`) |
| `/admin/worker-verifications`, `/admin/worker-verifications/:applicationId` | ADMIN |
| `/admin/service-categories` | ADMIN |

## Tests

- Backend: `WorkerVerificationIntegrationTest` (registration, rollback, pending access, admin
  list/approve/reject/revoke, resubmission, invalid transitions, document access, legacy workers and
  the backfill migration), `ServiceCategoryIntegrationTest`, `FileStorageServiceTest`,
  `UploadedFileValidatorTest`, and `ekyc/*Test` (provider responses are simulated; VNPT is never called). Test uploads go to `backend/target/test-storage`.
- Frontend: `WorkerRegistrationWizard.test.tsx`, `WorkerVerification.test.tsx`,
  `admin/AdminWorkerVerifications.test.tsx`.

## Known limitations

- Verification documents are retained with superseded applications as review evidence. There is no
  document retention policy or cleanup job yet.
- Files are stored unencrypted on the local disk; protect the storage directory with filesystem
  permissions and backups. Local storage does not work across multiple backend instances.
- Public worker registration has no rate limiting or CAPTCHA; a client can upload up to 40 MB per
  request.
- The frontend shows a cached verification status between refreshes (≤ 30 s on the verification
  page, until the next API call elsewhere). The backend always uses the current status.
- No email or push notification on approval/rejection; the worker sees the result in the app.
