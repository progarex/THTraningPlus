# Local authentication rearchitecture handoff

Producer: Backend Engineer.
Date: 2026-10-23.
Authority: ADR 0019, the supplied Build & Deploy specification and the Lead's
local rearchitecture authorization. This is not complete P1 or release sign-off.
No Azure deployment, resource discovery, Android cutover or SQL acceptance was
performed.

## Introduced encoded-namespace bypass: fixed locally

The reviewer reproduced an introduced raw-prefix mismatch: Fastify accepted
percent-encoded static API segments, so encoded app login paths could skip the
app-key gate and encoded web login paths could skip Origin selection. That
finding was real; the prior literal-path tests did not cover it.

The server now uses the resolved Fastify route URL as the authoritative
transport classification for known routes and decoded ASCII namespace
classification for unknown/raw-router failures. Auth namespaces must use the
literal three-segment spelling `/api/app/v1` or `/api/web/v1`. An encoded or
otherwise noncanonical namespace alias is rejected with
`400 NON_CANONICAL_API_PATH` **before** inspecting keys/versions, refreshing the
cache, recording last use or processing credentials. This policy also applies
in Fastify's malformed-URL and oversized-parameter router callbacks.

Percent-encoded route segments **below** a canonical namespace are still
subject to the normal app-key/version or web Origin/session/CSRF guards.
Resolved status-route metadata ensures an encoded `status` segment does not
accidentally refresh the cache or write last use. This is a canonical-path
policy, not a list of blocked example URLs.

Regression coverage generates single-character escapes for every namespace
position, whole encoded segments, combined encodings and encoded separators.
It exercises login, refresh, protected self, status, unknown paths, malformed
suffixes and oversized parameters with missing/wrong/revoked/valid keys and
missing/old/malformed/supported versions. It checks zero repository calls even
with an expired snapshot and a cold cache. Encoded web aliases are rejected
for missing, untrusted and trusted Origins before credential SQL; canonical
web paths still enforce Origin normally. The local server suite now has
**29 passing tests**; actual SQL and an independent deployed acceptance check
remain outstanding.

## Implemented transport boundaries

- Removed the shared `/api/v1` surface; there are no compatibility aliases.
- `/api/app/v1` checks `X-OT-App-Key` before body/parameter validation, token
  authentication and request-triggered SQL. This also covers unknown routes,
  malformed URL components and oversized router parameters.
- Keys are random 32-byte base64url secrets. SQL stores only peppered HMAC-SHA256
  digests; in-memory comparisons use fixed-length constant-time comparisons.
  ACTIVE and REVOKED records are cached. Missing/unknown/malformed keys return
  `401 APP_KEY_INVALID`; known revoked keys return `401 APP_KEY_REVOKED`.
- Valid keys also require a numeric `X-OT-App-Version` meeting the persisted
  minimum; absent, malformed or older versions return `426 APP_UPDATE_REQUIRED`.
- Android registration/login retain 15-minute JWTs and hashed, rotating
  30-day refresh tokens. Refresh and logout require the app key and refresh
  token, not an access JWT. Refresh replay commits family revocation before
  returning the generic error. Current SQL security versions and enabled state
  remain authoritative.
- `/api/web/v1` accepts only its opaque session cookie, never a bearer token or
  app key as authentication. The 32-byte cookie secret is stored only as a
  SHA-256 digest in SQL. Idle SQL expiry and browser cookie Max-Age are 12 hours,
  refreshed on successful authenticated activity. Cookies are HttpOnly,
  Secure and SameSite=Strict; explicit development HTTP loopback uses a
  differently named non-Secure cookie.
- Web login checks exact Origin before credential processing. Authenticated
  writes additionally require the session-bound `X-CSRF-Token`. Missing or
  mismatched Origin is `ORIGIN_NOT_ALLOWED`; invalid CSRF is `CSRF_INVALID`.
- No web registration or refresh route exists. Login/password change return
  `{user,csrfToken}`; `GET /me` returns the existing flattened Self projection
  plus `csrfToken`. Logout revokes the SQL web session and clears the cookie.
  Forced-change accounts can inspect self, change password and log out, but
  cannot access business operations. Web MEMBERs have that same limited surface
  even without a forced-change requirement.
- Login success/failure, threshold lockout and password changes/resets write
  password-free AuthEvents. Reset/disable/deletion revoke web sessions alongside
  existing Android families/security-version checks.

## Cache initialization, freshness and operations

**Cold-start availability limitation:** neither `createApp` nor production
startup connects to SQL. Startup emits `SERVER_READY` with
`appKeyCacheReady:false`. A cold cache rejects all Android keys, including
otherwise valid keys, with `APP_KEY_INVALID`; it never reloads in response to
an unknown key. This deliberately fails closed, not as a healthy Android
configuration. This local slice does **not** solve unattended Android
availability after F1 process restarts.

After every restart, an authenticated web ADMIN explicitly invokes:

```text
POST /api/web/v1/admin/app-keys/refresh
Origin: <exact PUBLIC_ORIGIN>
Cookie: <web session>
X-CSRF-Token: <session token>
Body: {}
Success: 204
```

The implemented route is in the generated OpenAPI and the frontend exposes its
explicit action. It authorizes in SQL, commits that transaction, then hydrates
the complete key/settings snapshot; failures return an error, never a fake 204.
There is no anonymous warm-up, timer or hidden first-request hydration.

Once hydrated, a **previously recognized ACTIVE key** on a non-status request
can refresh a snapshot aged ten minutes. It is checked again against the new
snapshot before continuing. Refresh failure prevents the request; stale
non-status authorization is not accepted indefinitely. Invalid/revoked keys
cannot refresh, update last use or otherwise acquire SQL.

`GET /api/app/v1/status` never loads SQL, writes last use or refreshes a stale
cache. It reports the currently cached configuration, so status-only traffic
can continue seeing an older snapshot until a valid non-status request or
explicit admin refresh occurs. This is the approved SQL-free status tradeoff,
not immediate cross-process revocation.

Admin key creation/revocation and status-setting writes publish to this process
only **after successful commit**. Hydration uses a mutation epoch to avoid
overwriting a newer administrative publication with an older snapshot. There is
no multi-instance cache distribution. SQL uniqueness on two active slots enforces
the two-key limit, in addition to the serializable application check.

Last use is recorded on accepted-key non-status traffic, at most once per ten
minutes per process/key; status-only use intentionally does not produce SQL
last-use writes. The timestamp is not a complete request audit.

## Added local surface and DTO agreement

- Admin `GET|POST /admin/app-keys`, `POST /admin/app-keys/{id}/revoke`,
  explicit `POST /admin/app-keys/refresh`, `GET|PUT /admin/status-settings`.
- Metadata: `{id,label,status,createdAt,revokedAt,lastUsedAt}`. List returns
  `{items,nextCursor:null}`. Create accepts `{label}` and returns metadata plus
  plaintext `key` exactly once. Revoke accepts `{}` and returns metadata.
  Third active creation returns `409 APP_KEY_LIMIT_REACHED`.
- Status settings body/result:
  `{minAppVersion,features:{clubs:boolean}}`.
- Existing owner/admin operations moved exclusively to web; added
  `GET /owner/clubs` and paged/searchable `GET /library/workouts`.
  The latter uses the existing packaged canonical 135-workout file, not a new
  SQL import. Canonical timed-station/endurance/variable-rep semantics were
  reconciled with the server validator so all 135 prescriptions validate.
- Existing member operations moved exclusively to app; added
  `GET /me/memberships` and `GET /me/export` (Self plus membership history).
  Handle lookup is `/clubs/{id}/handle-availability?handle=`.
  Membership-request input is `{handle,message?}`; persisted/projected
  membership `username` remains the existing per-club handle representation.
- Versioned writes retain their existing If-Match requirements.
- WOD duplicate accepts `{date}` and requires the source WOD If-Match; it
  returns a new DRAFT WOD with no publish time (201). Copy-week accepts
  `{sourceFrom,targetFrom,sourceVersions:[{id,version}]}` and returns
  `{items,nextCursor:null}` (200). Seven-day windows are inclusive, may begin
  on any weekday and may overlap. Date offsets, tracks and prescriptions are
  preserved; all copies are drafts. Copy-week compares the complete source
  identity/rowversion set under SQL UPDLOCK/HOLDLOCK before inserting, so stale
  additions/deletions/edits fail 412 rather than copying a different snapshot.
  The source week is bounded to 100 WODs; larger weeks fail
  `COPY_LIMIT_EXCEEDED`, and the UI must reject a paginated source preview.
  Each operation is within the existing serializable SQL transaction and
  checks current club ownership/role and archived status.

## Persistence and generated contract

`apps/web/db/002_transport_auth.sql` is additive; `001_initial.sql` was not
edited. New tables are WebSessions, AppKeys, AuthEvents and singleton
StatusSettings; Users gains lastLoginAt. Existing Sessions/RefreshTokens remain
Android families. Runtime grants are included for the additions.

`APP_KEY_PEPPER` is a separate canonical base64 secret of at least 32 bytes.
Changing it invalidates stored key digests; replacement keys and a refreshed
cache are required. Web cookie authentication does not require JWT signing
configuration; Android token issuance still does.

The actual existing generator is
`apps/web/scripts/generate-openapi.ts` (not a root scripts file). It now writes
the generated YAML directly to `contracts/openapi.yaml`. It does not read or
patch a handwritten endpoint inventory. All 54 implemented operations have
unique operation IDs and appropriate app-key/bearer or cookie/CSRF security.
Public web login explicitly declares `security:[]`; the document has an
explicit empty root security default and same-origin server metadata. Route
summaries are emitted by the helper. The source-mode development server and
compiled/packaged server now consistently serve the package's `dist/public`,
not the absent `src/public`.

## Verification evidence and remaining gates

Executed locally with the existing portable Node 24 toolchain/dependencies:

- `npm run typecheck`: server and client TypeScript passed.
- `npm run test:server`: **29 passed**, zero skipped. HTTP tests explicitly use
  a boundary repository, not a SQL emulator or real SQL evidence. Coverage
  includes every declared app operation with invalid/revoked keys; cold/stale
  caches; malformed/unknown paths; SQL-free status; two-key rotation; commit-only
  publication; last use; explicit admin warm-up; cookie-only web auth;
  Origin/CSRF; idle-expiry boundary; member/forced-change restrictions;
  refresh-replay commit ordering and audit statement boundaries. WOD-copy
  boundaries cover ownership, dates, preconditions, whole-week version sets,
  overlapping windows and all-or-nothing transaction expectations. The
  fake-repository rollback test is explicitly not a SQL transaction proof.
- Separate strict TypeScript checks of HTTP, WOD-copy and real-SQL test source
  passed (the normal application tsconfig excludes tests).
- `npm run generate:openapi`: passed.
- Contracts `npm run check`: structural/security/reference checks and all 135
  canonical fixtures passed; **54 generated operations**.
- Contracts `npm run check:target`: passed structural target-route parity.
  This is route inventory evidence, not functional/SQL/platform completion.
- Contracts `npm run generate`: OpenAPI TypeScript generation passed. It
  regenerates the standard generated declaration artifact, not a handwritten
  client. No linter suppression or permission weakening was used.
- `npm run test:sql`: **failed explicitly** on missing `SQL_TEST_SERVER`,
  with zero passed/zero skipped; no real SQL result is claimed.

The real-SQL lane now exists at `tests/server/sql.integration.ts`. It requires
SQL_TEST_SERVER, SQL_TEST_DATABASE, SQL_TEST_USER and SQL_TEST_PASSWORD, refuses
an existing database, and only creates/drops a disposable database named
`opentrainingplus_test_<unique suffix>`. With credentials, it exercises additive
migrations, actual hashed web sessions, CSRF, active-key constraints/cache
publication, SQL-free status, idle expiry, refresh replay, security-version
revocation, WOD duplicate/week-copy/version conflict and audit rows. Its
execution against SQL remains outstanding.

Despite route parity, target gaps remain: unattended cold-start Android
readiness, complete endpoint/role/ownership/concurrency matrix on real SQL,
country/slug fields, persisted rejection/decision metadata, archived WOD and
creation/update audit fields, bulk approval, SQL workout-library import,
complete GDPR export/anonymization audit policy and retention. Membership
history/export are not a complete portable account-data archive. All new SQL
DDL, race/transaction guarantees and real dependency behavior require the SQL
lane before acceptance. Android-generated-client cutover, browser/device E2E,
security sign-off and Azure/free-tier/cost observations are separate gates.
