# Home Repair

A home repair service marketplace that will connect customers who need home repairs with professional workers.
Implemented so far: project foundation, the authentication & authorization module
(see [docs/authentication.md](docs/authentication.md)), and worker registration with identity
verification, administrative approval and service category management
(see [docs/worker-verification.md](docs/worker-verification.md)), email verification codes on registration and
"Sign in with Google" for customers (see [docs/email-and-google-login.md](docs/email-and-google-login.md)),
customer profile, saved addresses, and password changes
(see [docs/customer-account.md](docs/customer-account.md)), customer service requests
(see [docs/service-requests.md](docs/service-requests.md)), worker job discovery with quotation
management (see [docs/quotations.md](docs/quotations.md)), and bookings with service execution,
price adjustments, rescheduling and completion (see [docs/bookings.md](docs/bookings.md)), plus private
transaction chat and in-app notifications (see [API and retention policy](docs/chat-and-notifications.md)).
Payments (VNPay Sandbox or cash), worker wallets, commission, settlement and simulated withdrawals are
described in [docs/finance.md](docs/finance.md).
See [worker matching and recommendations](docs/worker-matching.md) for scoring, eligibility and configuration.
See [reviews and worker reputation](docs/reviews.md) for eligibility, statistics, responses and moderation.
See [administration](docs/admin.md) for the admin dashboard, user and booking management, disputes,
reports, system settings and the audit log.
Customers can save map pins and workers can navigate to confirmed destinations in Homivo.
See [maps and live navigation](docs/maps-and-navigation.md) for provider setup and limitations.

## Technology stack

| Layer    | Technologies |
| -------- | ------------ |
| Frontend | React 19, TypeScript 6, Vite 8, Tailwind CSS 4, shadcn/ui, React Router 8, Axios, TanStack Query 5, React Hook Form, Zod 4, Lucide React, ESLint, Prettier, Vitest |
| Backend  | Java 21, Spring Boot 4.1 (Web MVC, WebSocket/STOMP, Security, Data JPA/Hibernate 7, Validation, Actuator, DevTools), JJWT, Flyway 12, Springdoc OpenAPI 3, Lombok, JUnit 6, Mockito, Spotless, Maven Wrapper |
| Database | MySQL 8 (InnoDB, utf8mb4), installed locally |

## Repository structure

```text
home-repair/
├── frontend/              React app (feature-based: src/app, components, features, pages, hooks, services, lib, types, styles)
├── backend/               Spring Boot app (modular monolith, base package com.homerepair)
│   └── src/main/resources/db/migration/   Flyway migrations
├── database/init.sql      Creates the empty home_repair database
├── docs/                  Project documentation
├── .github/workflows/     CI (build, lint, test)
├── .env.example           Backend local configuration template
└── AGENTS.md              Mandatory rules for AI coding agents
```

## Required software

- **Java 21 (JDK)** — e.g. Eclipse Temurin 21 or OpenJDK 21. `java -version` must report 21. Maven does **not** need to be installed; use `./mvnw`.
- **Node.js 24 LTS** (22.13+ also works) with npm — `node -v`, `npm -v`.
- **MySQL 8** running locally on port 3306.
- **Git**.

## Local setup

### 1. Database (once per computer)

You can use any existing local MySQL account that may create databases (e.g. the one you use for other
projects), or create a dedicated user:

```sql
CREATE USER IF NOT EXISTS 'home_repair_user'@'localhost' IDENTIFIED BY 'your_password';
GRANT ALL PRIVILEGES ON home_repair.* TO 'home_repair_user'@'localhost';
FLUSH PRIVILEGES;
```

In the `dev` profile the JDBC URL contains `createDatabaseIfNotExist=true`, so the `home_repair` database is created
automatically on first start. That database gets the server's default collation, so creating it first is
recommended (gives `utf8mb4_unicode_ci`):

```bash
mysql -u <your_user> -p < database/init.sql
```

Do not create tables manually — Flyway creates them when the backend starts.

### 2. Backend configuration (once per computer)

```bash
cp .env.example .env      # in the repository root; .env is gitignored
```

Edit `.env` and set `DB_PASSWORD` (and other values if yours differ):

```env
DB_HOST=localhost
DB_PORT=3306
DB_NAME=home_repair
DB_USERNAME=home_repair_user
DB_PASSWORD=your_password
JWT_SECRET=<output of: openssl rand -base64 48>
```

`JWT_SECRET` is required — the backend refuses to start without a Base64 key of at least 256 bits. Generate your
own; never share or commit it. The other authentication settings in `.env.example` have working defaults.

How it is loaded: `./mvnw spring-boot:run` activates the `dev` profile (configured in `pom.xml`), and
`application-dev.yml` imports `../.env` via `spring.config.import`. Spring Boot does not read `.env` files on its own;
this import is what makes it work. Real OS environment variables override values in `.env`.
If you run the app from an IDE, set the active profile to `dev` and the working directory to `backend/`.

### 3. Frontend configuration (optional)

The API base URL defaults to `http://localhost:8080/api`. To change it, copy `frontend/.env.example` to
`frontend/.env.local` and edit `VITE_API_BASE_URL`.

## Running the project

MySQL must be running. Use two terminals:

```bash
# Terminal 1 — backend (http://localhost:8080)
cd backend
./mvnw spring-boot:run
```

```bash
# Terminal 2 — frontend (http://localhost:5173)
cd frontend
npm install     # first time / after dependency changes
npm run dev
```

| URL | Purpose |
| --- | ------- |
| http://localhost:5173 | Frontend |
| http://localhost:8080/actuator/health | Backend health (includes DB status in `dev`) |
| http://localhost:8080/swagger-ui.html | Swagger UI |
| http://localhost:8080/v3/api-docs | OpenAPI JSON |

Swagger UI is only enabled in the `dev` profile. To call protected endpoints there: run `POST /api/v1/auth/login`,
copy `accessToken`, click **Authorize** and paste it.

### Hot reload

- **Frontend:** Vite HMR applies source changes instantly.
- **Backend:** Spring Boot DevTools restarts the app when compiled classes change. Recompile to trigger it
  (IntelliJ: *Build ▸ Build Project* / Ctrl+F9, or enable automatic build; VS Code Java compiles on save;
  or run `./mvnw compile` in another terminal). DevTools is excluded from the packaged jar.
- **Restart manually** (Ctrl+C, then `./mvnw spring-boot:run`) after changing `pom.xml`, `.env`, or when a restart
  does not pick up a change. New Flyway migrations are applied on startup/restart.

## Build and test

```bash
# Backend
cd backend
./mvnw test                # tests only
./mvnw clean package       # build jar (runs tests)
./mvnw verify              # tests + Spotless format check (what CI runs)
./mvnw spotless:apply      # auto-format Java code

# Frontend
cd frontend
npm run lint
npm run format:check       # npm run format to fix
npm test
npm run build
```

Backend integration tests need the local MySQL server. They use a **separate** database, `home_repair_test`
(override with `TEST_DB_NAME`), created automatically with the credentials from `.env`. Tests empty the auth tables
of that database before each test and refuse to run against a database whose name does not end in `_test`; the
development database is never touched. Uploaded test files go to `backend/target/test-storage`, and test documents
are generated placeholder images (never use real identity documents for testing or demos). CI starts the MySQL server pre-installed on the GitHub runner — no Docker.

## Database migrations (Flyway)

- Flyway is the only way the schema changes. Hibernate runs with `ddl-auto: validate`.
- Files go in `backend/src/main/resources/db/migration/`, named `VyyyyMMddHHmmss__description.sql`,
  e.g. `V20261201153000__create_users_table.sql`.
- Never edit or delete a migration that has been applied or pushed — add a new one.

Synchronization workflow:

1. Developer creates or modifies a JPA entity.
2. Developer (or AI agent) creates a corresponding Flyway migration.
3. Developer starts Spring Boot.
4. Flyway applies the migration to their local MySQL.
5. Developer commits and pushes the source code and migration files.
6. The other developer pulls the updated code.
7. The other developer starts Spring Boot.
8. Flyway applies the pending migrations to their local MySQL.

Flyway synchronizes **schema** changes only. Data you create locally (rows in tables) is not shared between computers.

## Authentication

Full details: [docs/authentication.md](docs/authentication.md).

- **Roles:** `CUSTOMER` and `WORKER` register publicly (workers through a multi-step form with identity documents,
  `POST /api/v1/auth/register/worker`); `ADMIN` is created only by the admin bootstrap. One role per user; ADMIN does
  not inherit other roles' access.
- **Worker verification:** `UNVERIFIED` → `PENDING` → `APPROVED` / `REJECTED` / `REVOKED`, separate from the account
  status. Only approved workers can use service-provider endpoints; the status is checked in the database on every
  request. Details: [docs/worker-verification.md](docs/worker-verification.md).
- **Tokens:** short-lived JWT access token (15 min) kept in frontend memory and sent as `Authorization: Bearer`;
  opaque refresh token (7-day session) in the HttpOnly cookie `hr_refresh_token` (`Path=/api/v1/auth`,
  `SameSite=Strict`), stored only as a SHA-256 hash, rotated on every refresh, with reuse detection.
- **Endpoints** (`/api/v1/auth`): `POST /email-verification/send`, `POST /email-verification/verify`,
  `POST /register`, `POST /register/worker`, `POST /login`, `POST /google`, `POST /google/register`,
  `POST /refresh`, `POST /logout`, `GET /me`.
- **Email verification:** customers and workers must enter a 6-digit code sent to their email before the account is
  created. Configure Gmail SMTP with `MAIL_*`; without it, the dev profile prints the code to the backend log.
- **Google sign-in:** customers only; set `GOOGLE_CLIENT_ID` (backend) and `VITE_GOOGLE_CLIENT_ID` (frontend).
- **Protected areas:** `/api/v1/customer/**` (CUSTOMER, including
  [service requests](docs/service-requests.md) and received [quotations](docs/quotations.md)),
  `/api/v1/worker/verification/**` (WORKER), `/api/v1/worker/wallet/**` and `/api/v1/worker/earnings` (WORKER), `/api/v1/worker/profile/manage/**` (WORKER), other
  `/api/v1/worker/**` (APPROVED WORKER, including jobs, quotations and [bookings](docs/bookings.md)), and
  `/api/v1/admin/**` (ADMIN). See [Worker profile and availability](docs/worker-profile.md) for the
  worker dashboard and public profile APIs.
- **CSRF / CORS:** auth POSTs require a trusted `Origin` header; CORS allows only `APP_CORS_ALLOWED_ORIGINS`.

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `JWT_SECRET` | — (required) | Base64 HMAC signing key, ≥ 256 bits |
| `JWT_ACCESS_TOKEN_EXPIRATION_SECONDS` | `900` | Access token lifetime |
| `JWT_REFRESH_TOKEN_EXPIRATION_SECONDS` | `604800` | Session lifetime (from login) |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Trusted frontend origins (comma-separated) |
| `AUTH_COOKIE_SECURE` | `true` (`false` in `dev`) | `Secure` flag of the refresh cookie |
| `AUTH_COOKIE_SAME_SITE` | `Strict` | `SameSite` of the refresh cookie |
| `ADMIN_BOOTSTRAP_ENABLED` … `ADMIN_PHONE_NUMBER` | disabled | Initial admin account (below) |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | empty / `587` | SMTP for verification emails (Gmail: App Password) |
| `GOOGLE_CLIENT_ID` | empty (disabled) | OAuth Web client ID for "Sign in with Google" |
| `APP_STORAGE_ROOT` | `storage` (in `backend/`) | Private directory for uploaded files: worker documents, avatars, request attachments (gitignored) |
| `APP_STORAGE_MAX_FILE_SIZE` | `5MB` | Max size per uploaded file |
| `APP_SERVICE_REQUEST_MAX_VIDEO_SIZE` | `20MB` | Max size of a service request video (keep below `spring.servlet.multipart.max-file-size`, 25MB) |
| `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` | empty (mock provider) | VNPay Sandbox credentials; see [Financial system](docs/finance.md) for all `APP_VNPAY_*` / `APP_FINANCE_*` variables |

### Creating the initial admin account

1. Add to your `.env` (use your own values; the password must be 8+ characters, the phone a Vietnamese mobile):
   ```env
   ADMIN_BOOTSTRAP_ENABLED=true
   ADMIN_EMAIL=admin@example.com
   ADMIN_PASSWORD=<a strong password>
   ADMIN_FULL_NAME=System Admin
   ADMIN_PHONE_NUMBER=0900000000
   ```
2. Start the backend. The log shows `Admin bootstrap: created admin account ...`. Invalid values stop the startup
   with a message naming the variables (never the password).
3. Set `ADMIN_BOOTSTRAP_ENABLED=false` and remove `ADMIN_PASSWORD` from `.env`.

The bootstrap is idempotent: if the email already exists nothing is changed — an existing admin keeps its password
and a customer/worker account is never promoted.

### Known security limitations

- Logout revokes the refresh session, but an already issued access token stays valid until it expires (≤ 15 min).
  The same applies when an account is suspended.
- A rotated refresh token presented again within 5 seconds (`AUTH_REFRESH_REUSE_GRACE_SECONDS`) is rejected but not
  treated as theft, to tolerate concurrent refreshes.
- Expired/revoked refresh token rows are not purged automatically yet.
- No rate limiting or account lockout on login; no email verification, password reset or MFA yet.

## Git workflow

- `main` is always buildable; never push directly to it or force-push.
- Create a branch per feature: `git checkout -b feature/<module>-<short-description>`.
- Work is split by business module; avoid unrelated changes to shared files.
- Before merging, pull `main`, check that your migration timestamps are newer than those already on `main`
  (rename unapplied ones if needed), and make sure CI passes.
- Open a pull request and let the other developer review it.

See [AGENTS.md](AGENTS.md) for the rules AI coding agents must follow.
