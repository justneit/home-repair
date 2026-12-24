# Authentication and Authorization

This document describes how authentication works in Home Repair. It matches the implementation in
`backend/src/main/java/com/homerepair/{auth,user,security,config}` and `frontend/src/features/auth`.

## Overview

- **Access token:** a short-lived JWT (HS256, 15 minutes by default), returned in the response body.
  The frontend keeps it **in memory only** and sends it as `Authorization: Bearer <token>`.
- **Refresh token:** an opaque random value (256 bits) in the HttpOnly cookie `hr_refresh_token`
  (`Path=/api/v1/auth`). The database stores only its SHA-256 hash. Every refresh rotates it.
- **Session:** all refresh tokens issued from one login share a `token_family_id`. A session lasts
  at most 7 days from login; rotation does not extend it.
- **Roles:** `CUSTOMER`, `WORKER`, `ADMIN`. Each user has exactly one role. ADMIN does **not**
  inherit CUSTOMER or WORKER permissions.
- **Account status:** `ACTIVE`, `INACTIVE`, `SUSPENDED`. New accounts are `ACTIVE`. This is
  independent of the worker verification status (see
  [worker-verification.md](worker-verification.md)).

## Workflows

### Registration

0. The email is verified first with a 6-digit code (`/email-verification/send` and `/verify`); the
   resulting `emailVerificationToken` is required by both registration endpoints. Customers can also
   sign in with Google. See [email-and-google-login.md](email-and-google-login.md).
1. `POST /api/v1/auth/register` with `role` = `CUSTOMER` (`WORKER` and `ADMIN` → 400). Workers
   register through `POST /api/v1/auth/register/worker` with identity documents; see
   [worker-verification.md](worker-verification.md).
2. The backend trims the email and phone, validates them, then normalizes them: email lower-cased,
   phone converted to `0XXXXXXXXX` (`+84 90 123 4567` → `0901234567`).
3. Duplicate email or phone → 409. Concurrent duplicates are caught by the unique constraints.
4. The password is hashed with BCrypt (work factor 12) and the account is saved as `ACTIVE`.
5. 201 with the safe user info. The frontend redirects to `/login` and shows a success message.

### Login

1. `POST /api/v1/auth/login` with email and password.
2. The password is checked **before** the account status. A wrong password always gives
   `401 INVALID_CREDENTIALS`, even for unknown, inactive or suspended accounts.
3. Correct password with status `INACTIVE` or `SUSPENDED` → `403 ACCOUNT_INACTIVE` / `ACCOUNT_SUSPENDED`.
4. On success the backend creates a new session (new family), returns the access token and user
   info, and sets the refresh cookie.
5. The frontend stores the token in memory and redirects by role: `/customer`, `/worker` or `/admin`.
   Workers whose verification is not `APPROVED` are then sent on to `/worker/verification`.
   If the user was sent to login from a protected page of their own area, they go back there.

### Token refresh

1. `POST /api/v1/auth/refresh` (cookie only; no access token needed).
2. The token row is loaded with `SELECT ... FOR UPDATE`, so concurrent refreshes of the same token
   run one after another and only one can succeed.
3. The backend checks:
   - Unknown token → `401 REFRESH_TOKEN_INVALID`.
   - Token already revoked:
     - Revoked within the last 5 seconds (`AUTH_REFRESH_REUSE_GRACE_SECONDS`): treated as a
       concurrent refresh. 401, and the session stays alive.
     - Revoked earlier: treated as **reuse** (likely theft). Every token of the family is revoked,
       ending the session. `401 REFRESH_TOKEN_REVOKED`.
   - Expired → `401 REFRESH_TOKEN_EXPIRED`.
   - User no longer `ACTIVE` → the family is revoked, 401.
4. Otherwise the old token is revoked, and a new token is issued in the same family with the same
   `expires_at`, all in one transaction. The response contains a new access token and a new cookie.
5. Any failed refresh also clears the cookie.

**Frontend behaviour:**

- An Axios response interceptor catches a `401` from a protected request, refreshes once and
  retries the request once.
- Concurrent requests share one refresh (single-flight).
- Across tabs, refreshes are serialized with the Web Locks API, so a waiting tab sends the cookie
  that was just rotated.
- Login, register, refresh and logout requests never trigger a refresh.
- If the refresh fails, the auth state is cleared and protected routes redirect to `/login`.

### Session restoration (page reload)

On startup `AuthProvider` calls `/refresh`. If the cookie is valid it receives a new access token
and the user. Route guards show a loading indicator until this finishes, so protected content never
flashes.

### Logout

`POST /api/v1/auth/logout`:

- Revokes the whole session (token family) identified by the cookie, clears the cookie with the same
  attributes, and returns 204.
- It is idempotent and works without a valid access token.
- The frontend clears the in-memory session and the TanStack Query cache, and tells other tabs
  (`BroadcastChannel`) to log out too.

> Ordinary logout revokes the refresh token family. An access token issued before ordinary logout remains valid until it expires (at most
> `JWT_ACCESS_TOKEN_EXPIRATION_SECONDS`, 15 minutes by default).

## Role-based access rules (backend)

| Path | Rule |
| --- | --- |
| `POST /api/v1/auth/register`, `/register/worker`, `/email-verification/send`, `/email-verification/verify`, `/login`, `/google`, `/google/register`, `/refresh`, `/logout` | Public (trusted Origin required) |
| `GET /api/v1/auth/me` | Authenticated |
| `GET /api/v1/service-categories` | Public |
| `GET /api/v1/workers/{id}` and its photo endpoints | Public when the profile is active and approved |
| `/api/v1/customer/**` | `CUSTOMER` |
| `/api/v1/worker/verification/**`, `/api/v1/worker/profile/manage/**` | `WORKER` (any verification status) |
| `/api/v1/worker/**` (everything else) | `WORKER` whose verification is `APPROVED` (checked in the database per request) |
| `/api/v1/admin/**` | `ADMIN` |
| `GET /actuator/health` | Public |
| `/swagger-ui.html`, `/v3/api-docs/**` | Public, but only served when `SWAGGER_ENABLED` (dev profile) |
| Everything else | Denied |

Status codes:

- `401`: missing, invalid or expired authentication. Codes `UNAUTHORIZED`, `INVALID_TOKEN`,
  `TOKEN_EXPIRED`.
- `403 FORBIDDEN`: authenticated but wrong role.
- `403 WORKER_VERIFICATION_REQUIRED`: a worker whose verification is not approved called a
  service-provider endpoint.

New modules must add their own rules in `SecurityConfig`.

## Tin nhắn dịch vụ và thông báo

Xem [API, WebSocket và chính sách lưu giữ tin nhắn](chat-and-notifications.md) để biết quyền
truy cập, trạng thái cuộc trò chuyện và các sự kiện gửi thông báo.

## Frontend routes

| Route | Access |
| --- | --- |
| `/` | Public |
| `/login`, `/register`, `/become-worker` | Guests (signed-in users are redirected to their role page) |
| `/customer` | CUSTOMER |
| `/worker/verification`, `/worker/profile` | WORKER (any verification status) |
| `/workers/:id` | Public for active, approved workers |
| `/worker` | WORKER with an `APPROVED` verification |
| `/admin`, `/admin/worker-verifications[/:id]`, `/admin/service-categories` | ADMIN |
| `/403` | Public |
| `*` | Not found |

Frontend guards only improve the user experience. The backend enforces every rule on its own.

## API contracts

All errors use one format:

```json
{ "status": 400, "code": "VALIDATION_ERROR", "message": "Invalid request data",
  "fieldErrors": { "email": "Invalid email address" } }
```

| Endpoint | Request | Success | Errors |
| --- | --- | --- | --- |
| `POST /register` | `{fullName, email, phoneNumber, password, role: "CUSTOMER", emailVerificationToken}` | `201` user | 400 `VALIDATION_ERROR`, 409 `EMAIL_ALREADY_EXISTS` / `PHONE_NUMBER_ALREADY_EXISTS` |
| `POST /register/worker` | multipart (see worker-verification.md) | `201` user | 400, 409, 413 `FILE_TOO_LARGE` |
| `POST /login` | `{email, password}` | `200` `{accessToken, tokenType, expiresIn, user}` + cookie | 401 `INVALID_CREDENTIALS`, 403 `ACCOUNT_INACTIVE` / `ACCOUNT_SUSPENDED` |
| `POST /refresh` | cookie | `200` same as login + new cookie | 401 `REFRESH_TOKEN_INVALID` / `_EXPIRED` / `_REVOKED` |
| `POST /logout` | cookie (optional) | `204` + cleared cookie | — |
| `GET /me` | Bearer token | `200` user | 401 |

- A POST to `/api/v1/auth/**` from an untrusted or missing Origin → `403 INVALID_ORIGIN`.
- User object: `{id, fullName, email, phoneNumber, role, status}`, plus `workerVerificationStatus`
  for workers only. The status is read from the database on each call and is **not** a JWT claim.

Validation:

| Field | Rule |
| --- | --- |
| `fullName` | Required, ≤ 100 characters |
| `email` | Required, valid format, ≤ 255 characters |
| `phoneNumber` | Vietnamese mobile number: `0`/`+84`/`84` + `3\|5\|7\|8\|9` + 8 digits; spaces, dots and dashes allowed |
| `password` | 8 characters up to 72 UTF-8 bytes (BCrypt's input limit) |

## Database schema

Created by Flyway migrations `V20261201160000__create_users_table.sql` and
`V20261201160100__create_refresh_tokens_table.sql`. Worker verification tables are described in
[worker-verification.md](worker-verification.md).

**`users`**

- `id` BIGINT PK auto-increment
- `full_name` VARCHAR(100)
- `email` VARCHAR(255), unique `uk_users_email`
- `phone_number` VARCHAR(20), unique `uk_users_phone_number`
- `password_hash` VARCHAR(255)
- `role` VARCHAR(20), check constraint
- `status` VARCHAR(20), check constraint
- `created_at`, `updated_at` DATETIME(6), UTC

**`refresh_tokens`**

- `id` BIGINT PK
- `user_id` FK → `users.id`, `ON DELETE CASCADE`
- `token_hash` VARCHAR(255), unique (hex SHA-256)
- `token_family_id` VARCHAR(36), a UUID
- `expires_at` DATETIME(6)
- `revoked_at` DATETIME(6), nullable
- `created_at` DATETIME(6)
- Indexes on `user_id`, `token_family_id` and `expires_at`

All columns are `NOT NULL` except `revoked_at`.

## Security decisions

- **CSRF:** Spring's CSRF token mechanism is disabled. Instead:
  - Bearer-authenticated API calls are not CSRF-prone, because browsers never attach the header
    automatically.
  - The only cookie-authenticated endpoints (`POST /api/v1/auth/**`) are protected by
    `TrustedOriginFilter`. It requires an `Origin` (or `Referer`) header that is a configured frontend
    origin or the API's own origin (for Swagger UI).
  - On top of that, the refresh cookie is `SameSite=Strict` and scoped to `Path=/api/v1/auth`.
- **CORS:** only the explicit origins in `APP_CORS_ALLOWED_ORIGINS`, with credentials. Wildcards are
  rejected at startup.
- **Signing key:** `JWT_SECRET` is read from the environment or the gitignored `.env`. Startup fails
  if it is missing, not Base64, or shorter than 256 bits.
- **JWT claims:** only `sub` (user id), `role`, `iss`, `aud`, `iat`, `exp` and `jti`. The signature,
  issuer, audience and expiry are all validated. Unsigned and `alg=none` tokens are rejected.
- **Access tokens:** the JWT filter checks the session version for customer and worker accounts.
  Inactive or suspended workers are blocked from profile management and public listing. Suspended
  accounts cannot refresh.
- **Secure defaults:** cookie `Secure=true` unless overridden (the dev profile sets `false` for
  `http://localhost`). Swagger is disabled outside the dev profile. Actuator exposes only `health`.
- **Admin accounts** cannot be registered. They are created only by the explicitly enabled
  bootstrap: idempotent, never overwrites credentials, never promotes an existing account, and never
  logs the password.

## Password changes

The shared password-change service increments the session version for [customers](customer-account.md)
and [workers](worker-profile.md). Bearer authentication and refresh rotation check this version, so
previous sessions stop working immediately. Tokens without a version start at version zero.
