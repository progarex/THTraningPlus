# Single-app P1 integration contract

Role: Migration Lead / Architect.
Status: P1 implementation agreement; generated OpenAPI is produced from routes.

## 2026-10-23 superseding transport agreement

Producer: Lead Architect / Orchestrator.
ADR 0019 and the latest Build & Deploy specification supersede the historical
shared `/api/v1` authentication and endpoint table below. New authoritative
prefixes are `/api/web/v1` (opaque SQL cookie session plus CSRF) and
`/api/app/v1` (app key first, then Android JWT/refresh transport). No compatibility
alias may expose the old unkeyed Android or browser bearer routes.

The complete target endpoint inventory is sections 5 and 6 of the supplied
specification. Generate `contracts/openapi.yaml` from implemented Zod routes;
generation must not make missing target endpoints look complete. Web login and
password change return `{user,csrfToken}`; web `GET /me` returns the self
projection plus `csrfToken`. The SPA resumes via `GET /me`, never
`POST /auth/refresh`; app refresh uses app key plus refresh token, no access JWT.
All authenticated web writes send `X-CSRF-Token` and exact Origin. Registration
is Android-only; web MEMBERs receive Android guidance.

App-key/status cache refresh is lazy on non-status requests; status and static
assets never touch SQL. Empty cache fails closed. Missing/invalid app key must
precede malformed-body, unknown-route and token errors. Administrative key
creation shows a random 32-byte-or-longer secret exactly once, persists only
its peppered HMAC digest and limits active keys to two. Revocation updates the
process cache immediately. Errors add APP_KEY_INVALID, APP_KEY_REVOKED and
APP_UPDATE_REQUIRED (426).

Noncanonical/percent-encoded aliases of the authentication namespaces are
rejected as `400 NON_CANONICAL_API_PATH` before cache, credentials or SQL.
Canonical routes retain the specified app-key-first 401/426 behavior.
Resolved router metadata must not permit encoded aliases to select an
unguarded transport.

The historical details below remain an inventory of the previous local
implementation, not evidence that the latest API or deployment is complete.

## Package boundaries

One package at `apps/web`:

- `src/server`: Fastify, authentication, SQL repository, routes and CLI.
- `src/shared`: Zod schemas and exported TypeScript DTOs.
- `src/client`: React SPA and accessible UI primitives.
- `db`: versioned SQL migrations.
- `tests/server`, `tests/client`: separately labelled evidence.
- Production output: `dist/server/index.js`, `dist/shared`, `dist/public`,
  canonical data/schema and SQL migrations in one ZIP, with production package
  metadata/dependencies. No runtime imports outside this artifact.

The frontend uses relative `/api/v1` only. No legacy Azure hostname or build-time
credential is included. API errors never fall through to SPA HTML.

## Shared models

- `Role`: `ADMIN | CLUB_OWNER | MEMBER`.
- `User`: `id`, `username`, `displayName`, `role`, `mustChangePassword`,
  `favouriteClubId` (nullable), `enabled`, `version`.
- `Club`: `id`, `name`, `city`, `timeZone` (IANA), `description`, `isListed`,
  `archived`, `version`, `hasLogo`.
- `Membership`: `id`, `clubId`, `userId`, `username` (per-club handle),
  `status` (`PENDING | APPROVED | REJECTED | LEFT | REMOVED`), `message`,
  `createdAt`, `decidedAt`, `retryAt`, `version`. Member/owner projections may
  additionally include display name and account username, never password hashes.
- `Wod`: `id`, `clubId`, `date` (`YYYY-MM-DD`), `title`, `track`, `sortOrder`,
  `workout` (the canonical prescription object), `notes`, `status`
  (`DRAFT | SCHEDULED | PUBLISHED`), `publishAt`, `version`.
- Lists use `{items, nextCursor}`; empty lists are real SQL outcomes, not
  unavailable-dependency fallbacks.
- Version is a base64 rowversion; ETag is its quoted strong form.

## Authentication

`POST /auth/register`: `{username,password,displayName,client?}` creates MEMBER.
`POST /auth/login`: `{username,password,client?}`.
`client` is `web | android`; it selects transport, never privileges.

Successful authentication returns `{accessToken,expiresIn,user}`; `expiresIn`
is 900 seconds. Only native/no-Origin requests may receive `refreshToken` in the
body. Web responses set the refresh cookie and omit that body field even when a
browser claims `client=android`. Reject untrusted/null Origin before credential
processing. Development cookie exceptions are confined to explicit loopback.

`POST /auth/refresh`: web cookie + exact Origin, or native `{refreshToken}` with
no Origin; rotation returns the same auth result. Used-token replay revokes its
family. Native client may include `client=android` in this request.

`POST /auth/logout`: revoke the presented session/family and clear cookie; do
not require an unexpired access token merely to revoke a valid refresh token.

`POST /auth/change-password`: bearer and
`{currentPassword,newPassword,client?}`; returns a fresh normal auth result.
Forced-change tokens are restricted to this operation and logout. Password
changes/reset/disable invalidate earlier sessions immediately via current SQL
state, not only JWT expiration.

JWT claims include `sub` user ID, `sid` SQL session/family ID and security
version. Role hints in tokens are never authorization. Refresh tokens are
random 256-bit values stored only as indexed hashes; never store credential
request/response bodies as idempotency receipts.

## API surface

All paths below are under `/api/v1`. Public routes are `/status` and the four
auth lifecycle routes. All other routes require current SQL authorization.

| Surface | Request/response agreement |
|---|---|
| `GET /status` | `{status,version,minAppVersion,features:{clubs},serverTime}`; SQL-free, HTTP 200 |
| `GET /me` | User plus `{memberships,ownedClubs}` |
| `PUT /me/favourite-club` | `{clubId: UUID|null}`; returns self |
| `DELETE /me` | Anonymize/end access, 204 |
| `GET /clubs?query=` | Listed active directory |
| `GET /clubs/{id}` | Accessible club; ETag |
| `GET /clubs/{id}/logo` | Authorized WebP, ETag; absent/inaccessible 404 |
| `GET /clubs/{id}/username-availability?username=` | `{available,normalizedUsername,reason}` |
| `POST /clubs/{id}/membership-requests` | `{username,message?}`; membership, 201 |
| `DELETE /me/memberships/{clubId}` | End own request/membership, 204 |
| `GET /clubs/{id}/wods?from=&to=` | Member published/date-visible WODs |
| `GET /me/wods/today` | `{club:Club|null,date:string|null,items:Wod[]}` |
| `GET /owner/clubs/{id}/requests` | Own-club pending list |
| `POST /owner/requests/{id}/approve` | Approved membership |
| `POST /owner/requests/{id}/reject` | `{reason?}`; rejected membership |
| `GET /owner/clubs/{id}/members?query=` | Own-club approved list |
| `DELETE /owner/clubs/{id}/members/{userId}` | Confirmed removal, 204 |
| `POST /owner/clubs/{id}/members/{userId}/reset-password` | `{temporaryPassword}`; only target MEMBER in own club |
| `GET /owner/clubs/{id}/wods?from=&to=` | Own-club date range including drafts |
| `POST /owner/clubs/{id}/wods` | Wod write; created Wod, 201 |
| `PUT /owner/wods/{id}` | Wod write; updated Wod |
| `DELETE /owner/wods/{id}` | Delete/retire own-club Wod, 204 |
| `POST /owner/wods/{id}/publish` | `{publishAt?:ISO|null}`; immediate/scheduled Wod |
| `PUT /owner/clubs/{id}/logo` | `{webpBase64}`; validated WebP <=100 KB, updated club |
| `PATCH /owner/clubs/{id}` | `{description?}`; updated club |
| `GET /admin/clubs?query=` | Admin all-club list |
| `POST /admin/clubs` | Club write; created Club, 201 |
| `PATCH /admin/clubs/{id}` | Partial Club write/archive; updated Club |
| `GET /admin/owners?query=` | CLUB_OWNER list |
| `POST /admin/owners` | `{username,displayName}`; `{user,temporaryPassword}`, 201 |
| `POST /admin/owners/{id}/reset-password` | `{temporaryPassword}` |
| `PATCH /admin/owners/{id}` | `{enabled:boolean}`; updated User |
| `PUT /admin/clubs/{id}/owners` | `{userIds:UUID[]}`; updated owner list |

Club write: `{name,city,timeZone,description?,isListed}`; PATCH can also set
`archived`. Wod write:
`{date,title,track,sortOrder,workout,notes?,status,publishAt?}`.
Reject unknown fields and invalid canonical workouts. Limit date ranges/pages.
Validate IANA time zones and calculate club-local “today” with Node ICU rather
than assuming SQL accepts IANA identifiers.

Use If-Match for edits/removals of versioned records; missing 428, stale 412.
Use If-None-Match only after fresh authorization for club/logo/WOD reads.
Credential responses and private JSON are `private, no-store`.

## Errors and configuration

RFC 7807 `{type,title,status,code,traceId,retryable?}`. Stable codes include
`VALIDATION_FAILED`, `INVALID_CREDENTIALS`, `RATE_LIMITED`,
`PASSWORD_CHANGE_REQUIRED`, `AUTHENTICATION_REQUIRED`, `FORBIDDEN`,
`NOT_FOUND`, `USERNAME_TAKEN`, `COOLDOWN_ACTIVE`, `VERSION_MISMATCH`,
`PRECONDITION_REQUIRED`, `DATABASE_NOT_CONFIGURED`, `DEPENDENCY_UNAVAILABLE`.
Never return SQL messages, credentials or raw submitted values in errors/logs.

Server starts and serves SPA/status without SQL. Business/auth operations fail
explicitly when SQL is missing; no fake users, clubs or JSON-file database.
Schema migration/admin bootstrap are explicit CLI commands, never startup work
or anonymous endpoints. Runtime production uses managed identity; local/CI
SQL credentials exist only in excluded environment/secret variables.
