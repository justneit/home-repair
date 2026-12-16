# Email Verification and Sign in with Google

## Email verification on registration

Customer **and** worker registration require proof that the user controls the email address.
The account is created only after the code was entered correctly.

1. `POST /api/v1/auth/email-verification/send` `{email, phoneNumber?}` — emails a 6-digit code.
   Rejected with `409` if the email (or the optional phone number) is already registered.
2. `POST /api/v1/auth/email-verification/verify` `{email, code}` — returns
   `{verificationToken, expiresInSeconds}`.
3. `POST /api/v1/auth/register` (customer) or `POST /api/v1/auth/register/worker` (worker, in the
   `data` part) with `emailVerificationToken`. The token must belong to the same email.

| Rule | Value |
| --- | --- |
| Code validity | 10 minutes; a code works once |
| Wrong guesses per code | 5 (then `VERIFICATION_CODE_ATTEMPTS_EXCEEDED`; request a new code) |
| Resend | at most once per 60 s and 5 times per hour per email (`429 VERIFICATION_CODE_RATE_LIMITED`) |
| Token validity | 60 minutes, single use |

- Codes and tokens are stored only as SHA-256 hashes (`email_verifications` table).
- The token is used up in the registration transaction **after** the duplicate checks; if the
  registration fails, the token stays usable.
- If the email cannot be sent: `503 EMAIL_DELIVERY_FAILED`, nothing is stored.
- Accounts created before this feature and the admin bootstrap are not affected.

Frontend: the customer form shows the code step after "Đăng ký"; the worker wizard shows it when
leaving step 1 (a verified email is remembered; changing it requires a new code). Both have
"Gửi lại mã" (with countdown) and "Đổi email".

### Configuring Gmail SMTP

1. Use a Gmail account with **2-Step Verification** enabled.
2. Create an **App Password**: Google Account → Security → App passwords (16 characters).
3. Add to the repository-root `.env`:

   ```env
   MAIL_HOST=smtp.gmail.com
   MAIL_PORT=587
   MAIL_USERNAME=your.address@gmail.com
   MAIL_PASSWORD=abcdefghijklmnop      # the App Password, without spaces
   MAIL_FROM=your.address@gmail.com    # optional, defaults to MAIL_USERNAME
   MAIL_FROM_NAME=Home Repair          # optional
   ```

4. Restart the backend (`.env` changes are not hot-reloaded).

The connection uses STARTTLS (required) with 10 s timeouts. Gmail limits sending (about 500
recipients per day for personal accounts) — fine for development and small deployments; use a
transactional email provider for production volume.

**Without `MAIL_HOST`** nothing is sent. In the `dev` profile the code is printed to the backend
log instead (`DEV verification code for …`), so registration can be tested locally; set
`MAIL_LOG_CODES=false` to disable that. Outside `dev` codes are never logged.

## Sign in with Google (customers)

1. The frontend shows Google's button (Google Identity Services, loaded from
   `accounts.google.com`) on the login and customer registration pages.
2. Google returns an ID token; the frontend sends it to `POST /api/v1/auth/google`.
3. The backend verifies the token locally: RS256 signature with Google's published keys, issuer,
   audience = our client ID, expiry, and `email_verified = true`.
4. Result:
   - **`SIGNED_IN`**: an existing customer (matched by Google account, or by the same email — the
     Google account is then linked). A normal session starts (access token + refresh cookie).
   - **`REGISTRATION_REQUIRED`**: no account yet. The frontend asks for full name (prefilled) and
     phone number and calls `POST /api/v1/auth/google/register` with the same ID token. A
     CUSTOMER account **without password** is created and signed in. No email code is needed;
     Google has verified the email.
5. Workers and admins cannot use Google sign-in (`403 GOOGLE_ACCOUNT_NOT_ALLOWED`); suspended or
   inactive accounts get the usual `403` codes.

Database: `users.google_subject` (unique, nullable) and `users.password_hash` became nullable
(`V20261204140100__add_google_login_to_users.sql`). Password login for a Google-only account always
fails with `INVALID_CREDENTIALS`. A customer who registered with a password can also use Google
with the same email; both methods keep working.

### Configuring Google

1. Google Cloud Console → APIs & Services → **OAuth consent screen**: configure it (External, app
   name, support email). While in "Testing" mode, add your test Google accounts as test users.
2. **Credentials → Create credentials → OAuth client ID → Web application.**
   - Authorized JavaScript origins: `http://localhost:5173` (and your production origin).
   - No redirect URI is needed (popup mode).
3. Copy the client ID (`…apps.googleusercontent.com`) into both:
   - repository-root `.env`: `GOOGLE_CLIENT_ID=…`
   - `frontend/.env.local`: `VITE_GOOGLE_CLIENT_ID=…`
4. Restart the backend and the Vite dev server.

Without these values the Google button is hidden and the endpoints answer
`503 GOOGLE_LOGIN_UNAVAILABLE`. The client ID is not a secret; no client secret is used.

## Error codes

| Code | HTTP | Meaning |
| --- | --- | --- |
| `EMAIL_NOT_VERIFIED` | 400 | Registration token missing/invalid/expired/used or for another email |
| `VERIFICATION_CODE_INVALID` | 400 | Wrong code |
| `VERIFICATION_CODE_EXPIRED` | 400 | Code expired or already used |
| `VERIFICATION_CODE_ATTEMPTS_EXCEEDED` | 400 | 5 wrong guesses |
| `VERIFICATION_CODE_RATE_LIMITED` | 429 | Code requested too often |
| `EMAIL_DELIVERY_FAILED` | 503 | SMTP failure |
| `GOOGLE_LOGIN_UNAVAILABLE` | 503 | Google not configured or Google's keys unreachable |
| `GOOGLE_TOKEN_INVALID` | 401 | Invalid/expired token or unverified Google email |
| `GOOGLE_ACCOUNT_NOT_ALLOWED` | 403 | Not a customer account, or the email is linked to another Google account |

## Tests

`EmailVerificationIntegrationTest`, `GoogleLoginIntegrationTest`, `JwksGoogleTokenVerifierTest`
(backend) use a capturing email sender and a fake Google verifier (`support/TestAuthConfig`); no
email is sent and Google is not contacted. Frontend: `RegisterForm.test.tsx`,
`WorkerRegistrationWizard.test.tsx`, `GoogleSignIn.test.tsx`.

## Limitations

- Real delivery through Gmail and a real Google sign-in have not been tested automatically; they
  need your credentials (see the configuration steps above).
- Rate limits are per email address only (no per-IP limit or CAPTCHA).
- Emails are sent synchronously during the request (typically 1–3 s with Gmail).
- No "forgot password", password change, or setting a password for Google-only accounts yet.
