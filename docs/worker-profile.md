# Worker profile and availability

Workers manage their profile at `/worker/profile` and change their password at `/worker/settings`.
The dashboard reads the existing account and
verification applications. Phone number, introduction, structured service areas, and portfolio
edits apply immediately. Changes to the name, date of birth, residential address, verification photo,
certificates, experience, or service categories use the existing verification form and admin review.

The latest application and the effective approved application are tracked separately. A pending or
rejected revision leaves the previous approval in effect. Approving a revision switches the
approved snapshot. Revoking the effective approval removes public access and resets availability
to `UNAVAILABLE`. Every application and decision remains in the verification history.

## Owner API

All paths in this table are relative to `/api/v1/worker/profile/manage`. The API uses the worker
identified by the bearer token and requires an active account. Portfolio operations look up items
within that worker's profile.

| Method and path | Request | Success |
| --- | --- | --- |
| `GET` (base path) | — | `200` profile ID, private contact and identity fields, effective and latest verification statuses, professional information, areas, availability, portfolio |
| `PUT /contact` | `{"phoneNumber":"0912345678"}` | `204` |
| `PUT /introduction` | `{"introduction":"…"}`, 1–2000 characters | `204` |
| `GET /locations/provinces` | — | `200` array of `{code,name}` |
| `GET /locations/provinces/{provinceCode}/wards` | — | `200` array of `{code,name}` |
| `PUT /service-areas` | `{"areas":[{"provinceCode":"01","wardCode":"00004"}]}`, 1–10 entries | `204` |
| `PUT /availability` | `{"availability":"AVAILABLE"}` or `{"availability":"UNAVAILABLE"}` | `204` |
| `POST /portfolio` | Multipart JSON part `data` with optional `title` and `description`, plus image part `photo` | `201` item |
| `PUT /portfolio/{id}` | `{"title":"…","description":"…"}` | `200` item |
| `DELETE /portfolio/{id}` | — | `204` |
| `GET /portfolio/{id}/photo` | — | `200` image |
| `PUT /password` | `{currentPassword,newPassword,confirmPassword}` | `204` and clears the refresh cookie |

A missing or null `wardCode` selects the entire province. The server validates province and ward
codes against the existing Vietnamese location catalogue, removes duplicate selections, and
consolidates wards already covered by a province-wide selection. Historical free-text areas remain
visible to workers until they save structured locations. Public profiles use those structured
locations to avoid exposing addresses entered in historical free-text fields.

For revisions, use `POST /api/v1/worker/verification/applications` with the existing multipart
contract from [worker-verification.md](worker-verification.md). The verification response's `status`
is effective status and `currentApplication.status` is the latest review status. A second pending
submission receives `409 VERIFICATION_STATUS_CONFLICT`. Only administrators decide applications.

Portfolio items contain `id`, `title` (up to 100 characters) and `description` (up to 1,000 characters).
Workers can add up to 12 images. Uploads accept JPEG and PNG, subject to the configured storage
limit (5 MB by default). The server re-encodes images without metadata. The original identity profile
photo is kept in private verification storage. The public endpoint serves a metadata-stripped copy.

Enabling availability requires active account status and effective approval. New profiles start
`UNAVAILABLE`. Profile management returns `401` for invalid or missing authentication, `403` for a
disallowed account or availability operation, and `404` for portfolio items outside the worker's
profile. Successful password changes invalidate the worker's existing access and refresh tokens.

## Public API

| Method and path | Success |
| --- | --- |
| `GET /api/v1/workers/{id}` | `200` with ID, display name, verification and availability statuses, whether there is a profile photo, introduction, experience, active approved category IDs and names, structured area names, and portfolio metadata |
| `GET /api/v1/workers/{id}/photo` | `200` with the currently approved profile image |
| `GET /api/v1/workers/{id}/portfolio/{itemId}/photo` | `200` with the worker's portfolio image |

`id` is the worker profile ID. All three endpoints return `404` for unpublished profiles. An active
approved worker remains publicly viewable in either availability state. Portfolio items are
worker-submitted work samples. The public page loads [ratings, completed jobs and reviews](reviews.md) separately.

## Future job discovery

`V20261204140300__add_worker_profile_management.sql` backfills the effective approval reference for
existing approved workers and adds indexes for effective verification, availability, and structured
coverage. A future opportunity query should require an active account, effective approval,
`AVAILABLE`, a matching active category from the approved application, and a matching ward or
province-wide selection. Existing commitment access should be based on participation in the
commitment. There is currently no job routing or booking workflow.
