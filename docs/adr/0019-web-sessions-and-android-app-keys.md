# ADR 0019: Separate web sessions and Android app-key transport

Producer: Lead Architect / Orchestrator.
Date: 2026-10-23.
Status: Accepted for local implementation; no deployment approval.

## Authority and reuse

The 2026-10-23 Build & Deploy specification supersedes ADR 0018's shared
`/api/v1` bearer transport and historical cloud-inventory statements. Reuse
`apps/web`, its Fastify/Zod/React implementation, canonical 135-workout library,
SQL migrations, branding and the existing offline Android application. Do not
create another application or delete unrelated dirty work.

One process, origin and Linux ZIP remain the deployment unit. Runtime SQL uses
the Web App's system-assigned managed identity. Only an F1 Linux plan, Web App,
SQL logical server/free-offer database and EUR 5 RG budget are intended in
`rg-opentrainingplus`. The owner reports previous resources deleted; historical
inventory is not current discovery, and no old-resource access is authorized.

## Transport contract

- `/api/web/v1`: database-backed opaque cookie sessions, not browser JWTs.
  Hash session IDs in SQL; expire after 12 hours of inactivity. Cookies are
  HttpOnly, Secure and SameSite=Strict. Exact Origin and a session-bound
  `X-CSRF-Token` are required for authenticated writes. Login checks Origin
  before credential processing. Local HTTP exceptions are loopback-only.
- `GET /api/web/v1/me` resumes the cookie session and returns its CSRF token
  with current user/ownership/membership data. Login and password change return
  `{user, csrfToken}`; web logout invalidates the SQL session.
- Web self-registration is removed. MEMBER login can display only the Android
  app guidance, password-change and logout flows, not web club management.
- `/api/app/v1`: validate `X-OT-App-Key` before request-body validation,
  routing, user authentication or request-triggered SQL. The SPA never sends
  this key. Invalid/missing keys return APP_KEY_INVALID, revoked keys return
  APP_KEY_REVOKED; unsupported `X-OT-App-Version` returns APP_UPDATE_REQUIRED.
- Android login/register return the existing 15-minute JWT and rotated,
  hashed 30-day refresh token. Every protected operation reads current user,
  security version and club authorization from SQL.
- The owner explicitly approved that `/auth/refresh` needs an app key and
  refresh token, **not an unexpired access JWT**. Otherwise expired access
  tokens could never be refreshed. Logout may similarly revoke a refresh
  family without an unexpired JWT.
- Forced-password-change credentials allow only self inspection needed for
  the change screen, password change and logout, never business operations.

## SQL-free status and cached configuration

App keys contain at least 32 random bytes. Persist only HMAC-SHA256 digests
under an app-setting pepper. Cache active AND revoked digests so errors can
distinguish revocation; compare fixed-size digests in constant time. Limit to
two active keys, show plaintext only on creation and expose last-used metadata.

The owner explicitly approved **lazy refresh on non-status requests**, at most
every ten minutes, instead of a background SQL timer. `/api/app/v1/status`
never connects to SQL, including when the cache is empty or expired. An empty
cache fails closed; it is not a bypass or a fake healthy configuration.
Warm-up must be explicit and observable, and deployment verification must
exercise cache readiness before claiming Android availability. Admin key
rotation/revocation and status-setting updates refresh the same-process
snapshot immediately after commit. No health check or keep-alive queries SQL.

Minimum app version and feature flags are persisted and cached with keys.
Status is `{status,version,minAppVersion,features,serverTime}`. Cache freshness,
process restart, revocation delay and pepper rotation belong in the runbook.

## Data additions and preservation

Add versioned migrations; do not edit an already-applied initial migration:

- Hashed opaque web sessions with user/security version, CSRF binding,
  inactivity expiry and revocation; keep Android token families separate.
- `AppKeys`: label, fixed-size key digest, ACTIVE/REVOKED, creation/revocation
  and last-use timestamps; no recoverable key.
- `AuthEvents`: password-free login, lockout and password-change audit events.
- Singleton status settings: minimum version and supported feature flags.

Existing normalized lowercase usernames, enabled flag and token-family tables
may be retained as internal equivalents, but DTOs/constraints must preserve
the new specification's semantics. Other gaps (country, archived WODs,
library SQL import, export, duplicate/copy-week and membership projections)
must remain tracked, not silently declared implemented.

## Security and acceptance

Only canonical literal authentication namespaces are supported. Percent-encoded
or otherwise noncanonical aliases of `/api/app/v1` and `/api/web/v1` are rejected
with `400 NON_CANONICAL_API_PATH` before credentials, cache updates or SQL.
This is an intentional URL policy, not an alias to an unguarded handler.
Fastify's resolved route namespace must independently select its security
controls; raw URL prefix matching alone is insufficient. The same policy
applies to unknown/malformed routes and low-level router errors. Regression
tests must cover encoded namespace bytes, not just literal endpoint strings.

An APK key is extractable: it identifies a client, never authorizes a user.
Google Play Integrity and email password reset are future options, not
resources to provision now.

QA must cover the new boundaries before release: every app route including
unknown paths and malformed bodies rejects missing/invalid/revoked keys before
SQL, version enforcement, rotation, cookie-only web auth, CSRF/Origin, inactivity,
refresh replay, and no key in logs or SPA output. Real SQL, Android/device,
deployed E2E and 48-hour cost/quota observations are separate gates.
