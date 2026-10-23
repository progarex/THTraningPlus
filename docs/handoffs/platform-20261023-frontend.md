# 2026-10-23 frontend handoff

Producer: Frontend Engineer. Scope: authorized local web-auth rearchitecture,
not platform phase completion or deployment.

## Implemented

- `apps/web/src/client/api.ts`: cookie-only `/api/web/v1` transport.
  Boot uses one shared `GET /me` operation and at most three read attempts
  (500/1000 ms backoff for network failures or HTTP 502/503/504).
  There is no web refresh, bearer token, registration, or Android-key transport.
  Authenticated writes send the in-memory session CSRF binding. No mutations are
  automatically retried. HTTP 401 ends the local session explicitly.
- Login and password-change bodies omit Android `client` fields. Their
  `{user,csrfToken}` responses use the backend's shared web DTOs.
  Generation guards discard stale account reads. Auth mutations are serialized,
  including revoking an in-flight login before completing logout; password
  changes preserve the new CSRF binding for a queued logout. Failed server
  logout is clearly reported instead of claiming confirmed revocation.
- `App.tsx`: login-only landing page with original branding/preferences;
  forced password change; MEMBER guidance in English and Spanish, with password
  change/sign-out only. No member club-management requests or UI are mounted.
  Existing administrator and club-owner screens remain available.
- `admin.tsx`: App keys and Status settings tabs. Key creation sends `{label}`;
  the `{...metadata,key}` secret is displayed only in a dismissible creation
  dialog with a one-successful-copy control and clipboard-failure guidance.
  Closing/unmounting clears the displayed secret. Lists render metadata only:
  id, label, translated status, creation/revocation/last-use timestamps.
  Revocation requires an explicit confirmation describing Android impact.
  The explicit bilingual "Refresh Android configuration cache" action POSTs
  `/admin/app-keys/refresh` with `{}` and CSRF; it does not run automatically.
  UI explains that an administrator must refresh after every server restart
  before Android online access can resume, and displays success/failure.
  Status settings GET/PUT use `{minAppVersion,features:{clubs}}`.
- `models.ts` aliases the backend's `WebAuthResult`, `WebMe`, `AppKey` and
  `StatusSettings`; no shared files were modified by this agent.
- `locale.tsx` adds explicit bilingual session-change, CSRF, Origin and key-limit
  notices. Existing theme/language preferences are the only browser persistence
  used here; app-key plaintext and CSRF credentials are not persisted.
- `ui.tsx`, `admin.tsx`, `builder.tsx`, `programming.tsx`: narrowly correct
  existing optional-prop declarations for `exactOptionalPropertyTypes`, preserving
  owner editing behavior while allowing the client typecheck/build to pass.
- Follow-up authorized owner feature slice in `programming.tsx`: accessible
  EN/ES Duplicate and Copy week controls. Duplicate chooses a destination club
  date and sends the source WOD row version. Copy week supports any seven-day
  window (not Monday-only), fetches a fresh complete source snapshot, displays
  source/destination ranges and per-WOD date mapping, and requires a separate
  explicit confirmation. It rejects pagination or more than 100 sources rather
  than copying a partial week. It sends every source id/version, clears the
  preview after a conflict or date change, never retries mutations, and reports
  the actual number of new drafts, including zero for an empty week. Copies
  are clearly described as drafts without publication schedules; originals and
  existing destination workouts are not replaced.

## Contract coordination

Confirmed directly with Backend Engineer
`f19c649d-d9cf-41c6-b6c7-7863df95668d`:

- `GET /me`: existing flattened Self projection plus `csrfToken`.
- Login/password change: `{user,csrfToken}`.
- Keys: `{items,nextCursor:null}`, metadata
  `{id,label,status:'ACTIVE'|'REVOKED',createdAt,revokedAt,lastUsedAt}`;
  create adds the one-time `key` field. Revoke uses POST with `{}` body.
- Status settings body and result: `{minAppVersion,features:{clubs:boolean}}`.
- Duplicate: `POST /owner/wods/{id}/duplicate` body `{date}` with source
  `If-Match` returns HTTP 201 WOD, always DRAFT with `publishAt:null`.
- Copy week: `POST /owner/clubs/{id}/wods/copy-week` body
  `{sourceFrom,targetFrom,sourceVersions:[{id,version}]}` returns HTTP 200
  `{items,nextCursor:null}`. Preview reads source through `sourceFrom+6` with
  `limit=100`; no club `If-Match` is sent because the complete source versions
  are in the body. Server compares the full source set, so additions/deletions/
  edits can produce 412 `VERSION_MISMATCH`. Overlapping windows are supported.
- Errors include `AUTHENTICATION_REQUIRED`, `CSRF_INVALID`,
  `ORIGIN_NOT_ALLOWED`, `APP_KEY_LIMIT_REACHED`.
- Follow-up static verification: backend `src/server/app.ts` implements admin
  `POST /admin/app-keys/refresh`, empty-object body and HTTP 204, scheduling cache
  hydration after commit. `contracts/openapi.yaml` declares the exact
  `/api/web/v1/admin/app-keys/refresh` operation, required empty-object JSON body,
  204 response and web-session/CSRF security. Backend HTTP and SQL integration
  tests contain calls to this operation; their execution remains backend-owned.

## Validation performed

Using the lead-provided portable Node v24.22.1 and existing `node_modules`,
without installing/restoring packages:

- `npm.cmd run test:client`: **22 tests passed, 3 files**, including the
  owner duplicate/copy-week follow-up.
- `node_modules\.bin\tsc.cmd -p tsconfig.client.json --noEmit`: passed.
- `npm.cmd run build:client`: passed; Vite generated the production bundle.
  Latest username-pattern follow-up bundle: JS 458.26 kB / gzip 133.50 kB.
- `node --test tests/tooling/web-transport.test.mjs`: passed (lead-owned
  built-artifact check; this agent did not edit that test).
- Editor diagnostics for client and client tests: no errors.
- Source scan: no legacy `/api/v1`, `/auth/refresh`, access/refresh token,
  bearer, Android-key-header/build-key/pepper references in client TS/TSX.

Tests are in the preconfigured `apps/web/tests/client` location:
`api.test.ts`, `platform.test.tsx` and `programming.test.tsx`. They cover cookie/CSRF transport, bounded
boot retry, mutation non-replay, 401/403 behavior, stale-read/account isolation,
login/logout sequencing, password-change binding, failed logout notices,
login-only UI, forced-password restriction, EN/ES MEMBER guidance, one-time key
display/copy/non-persistence/non-transmission, revoke confirmation and settings DTO.
They also verify that Android-cache warm-up requires explicit administrator action.
The editor test runner did not discover this workspace's tests; the repository's
Vitest command above executed them successfully.

Owner-copy follow-up: `tests/client/programming.test.tsx` adds seven targeted
component tests; all seven and the client typecheck passed. Coverage includes
duplicate date/source version, explicit confirmation, stale-version non-replay,
Spanish controls/cancellation, fresh whole-week snapshots and date offsets,
partial-page rejection, mandatory re-review after conflict and empty-week results.

Browser-smoke follow-up: corrected every username/handle HTML `pattern` in
`App.tsx`, `admin.tsx` and the retained `member.tsx` to use an escaped literal
hyphen through a JSX JavaScript string (`\\-` in source, `\-` in the DOM).
Chromium's Unicode-sets (`v`) pattern parser now accepts these character classes.
The other frontend HTML pattern, the rep-scheme numeric/comma class, has no
hyphen or Unicode-set incompatibility. Backend validation remains authoritative.
Login and Create owner tests compile the actual DOM pattern with
`new RegExp(input.pattern, 'v')`, accept supported punctuation and verify
`validity.patternMismatch` for unsupported `+` or `/`.
Targeted `platform.test.tsx`: **7 tests passed**; client typecheck, editor
diagnostics and `build:client` also passed after this fix.

## Remaining gates / explicitly not claimed

- Component tests use in-memory HTTP mocks. Real browser cookie flags, Origin
  enforcement, SQL session inactivity, authorization and key-cache behavior need
  backend/integration verification; no SQL, Azure, deployed E2E or device checks
  were run by this agent.
- No native Android, shared schemas, server, packages, pipeline, infrastructure
  or other documentation files were edited. Existing dirty work was retained.
- This slice does not implement unrelated spec gaps such as country fields,
  archived WODs, export, or Android integration. Duplicate/copy-week component
  coverage does not establish real SQL or release-level feature parity.
- No global phase, release readiness, cloud inventory or deployment approval is
  inferred from the passing frontend checks.
