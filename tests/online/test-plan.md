# Online platform QA test plan — P0 design

Status: **design only; no online test execution or release approval**.
Written before implementation. The Tech Lead owns the contract and phase gates.
This plan is not permission to start P1–P4 or to implement missing routes.

## 1. Sources, scope and evidence rules

- Requirements: user attachment `Pasted text #1.txt`, OpenTraining+ online
  platform specification, sections 2–9.
- Future authority: `contracts/openapi.yaml`, `contracts/workout.schema.json`
  and their freeze ADR. Neither contract existed at this plan's initial review.
  Reconcile every operation and expectation below after the Lead publishes them.
- Existing Android evidence: `docs/qa/share-studio-gps-verification.md`.
  Its focused API26/API35 results are historical baseline evidence, not proof
  that the online candidate passes. Broader Compose/capture failures, missing
  device coverage and physical GPS/release gates remain open.
- Seed source inspected: `assets/opentraining_workout_library.json`,
  `schemaVersion: 1`, 135 workouts. No existing backend contract substitutes for
  the Lead-owned online contract.
- Ownership: QA changes only this plan and `docs/handoffs/online-qa-p0.md`.
  Artifacts communicate requirements and blockers; no application, test-runner,
  infrastructure, dependency or Android build changes in P0.

Every future result must carry case ID, contract/schema/commit versions,
environment, sanitized fixture IDs, timestamp, actual response and assertion,
plus cleanup outcome. Use PASS, FAIL, BLOCKED or NOT RUN. An expected denial is
a passing negative test only after executing it and checking its full oracle.
Never call a blocked/missing endpoint, stub, schema mock or historic run a real
API/SQL/identity/E2E pass.

## 2. Gates and planned execution layers

| Gate/layer | Entry and required evidence | Current status |
| --- | --- | --- |
| P0 design | Lead freezes contract/schema, data model, auth policy and ADRs; resolves blockers in section 12 | Plan authored; contract reconciliation pending |
| P1 foundations | Explicit Lead phase approval; isolated SQL test DB, migrations, identity fixtures and CI credentials available | NOT RUN |
| P2 contract/mock | Explicit phase approval; contract validator and generated clients; mocks for UI paths including failures | NOT RUN; mocks cannot prove auth or SQL invariants |
| P2 unit/component | Pure normalization/date/schema tests; API authorization service; Android cache/account isolation and UI rollback | NOT RUN |
| P3 integration | Real dev API, Azure SQL, Entra tenant, web origin, Android client and synthetic accounts; all role-matrix rows exercised | NOT RUN / resource-dependent |
| P4 hardening | Explicit phase approval; full regressions, security review, real cold-start/cost observations, privacy acceptance | NOT RUN |

Use real SQL Server/Azure SQL for filtered indexes, transactions, rowversion,
collation and races; SQLite/in-memory repositories are insufficient evidence.
Run identity validation against the configured tenant, not just forged local
claims. Azure free-tier/cost/auto-pause assertions need actual deployment and
observations. No Azure, SQL, identity, E2E, Gradle, ADB or install commands have
been run for this design task.

## 3. Authorization matrix design

### Fixtures and expansion

Create active clubs A/B (listed), C (unlisted), D (archived), with disjoint
owners, members, requests, WODs and audit events. Each has draft, scheduled,
published and archived WOD fixtures. Create identities:

- `PA`: database-confirmed platform admin.
- `OA`: owner of A, no membership; `OB`: owner of B, no rights in A.
- `MA`: APPROVED in A, no ownership; `MB`: APPROVED only in B.
- `P/R/L/X`: PENDING/REJECTED/LEFT/REMOVED membership in A.
- `U`: active signed-in user without membership or ownership.
- `D`: DISABLED account, repeated with former admin/owner/member privileges.
- `AN`: anonymous; also expired, malformed, wrong audience/issuer and invalid
  signature tokens (invalid tokens are not valid anonymous access).

Expand **each method/path row** across every identity above, then self/other
user and own/other club/resource. Repeat combined roles: an owner of B who is
a member of A has member-only permissions in A; ownership alone must not imply
APPROVED membership or favourite eligibility. PA is global, not club-scoped.

Legend: `Y` allowed subject to state/preconditions; `PUB` listed public data only;
`SELF` current caller only; `N` deny; `TBD` contract decision blocks an oracle.
For mutations, `Y` means the documented success response, not necessarily 200.
Public fixtures below are active/listed unless explicitly varied.

| Method + path under `/api/v1` | PA | Owner own / other club | Member own / other club | U; P/R/L/X in A | D | AN |
| --- | --- | --- | --- | --- | --- | --- |
| GET `/meta` | Y | Y / Y | Y / Y | Y | PUB* | Y |
| GET `/me` | SELF | SELF / SELF | SELF / SELF | SELF | N | N |
| PUT `/me/favourite-club` | SELF approved only | SELF approved only / same | SELF approved only / same | N without approval | N | N |
| GET `/clubs` | PUB | PUB / PUB | PUB / PUB | PUB | PUB* | PUB |
| GET `/clubs/{clubId}` | Y | Y / PUB | Y / PUB | PUB | PUB* | PUB |
| GET `/clubs/{clubId}/username-availability` | Y | Y / Y | Y / Y | Y | N* | TBD |
| POST `/clubs/{clubId}/membership-requests` | SELF | SELF / SELF | SELF; active duplicate denied / SELF | SELF with cooldown/state checks | N | N |
| DELETE `/me/memberships/{clubId}` | SELF | SELF / SELF | SELF / SELF | SELF pending cancel; terminal-state policy TBD | N | N |
| GET `/clubs/{clubId}/wods` | Y management view TBD | Y / N | Published only / N | N | N | N |
| GET `/me/wods/today` | SELF approved favourite | SELF approved favourite / same | SELF approved favourite / same | 204 if no eligible favourite | N | N |
| DELETE `/me` | SELF | SELF / SELF | SELF / SELF | SELF | TBD privacy recovery | N |
| PATCH `/clubs/{clubId}` | Y | Y profile fields only / N | N / N | N | N | N |
| GET `/clubs/{clubId}/membership-requests` | Y | Y / N | N / N | N | N | N |
| POST `/clubs/{clubId}/membership-requests/{id}/approve` | Y | Y / N | N / N | N | N | N |
| POST `/clubs/{clubId}/membership-requests/{id}/reject` | Y | Y / N | N / N | N | N | N |
| GET `/clubs/{clubId}/members` | Y | Y / N | N / N | N | N | N |
| DELETE `/clubs/{clubId}/members/{userId}` | Y | Y / N | N / N | N | N | N |
| POST `/clubs/{clubId}/wods` | Y | Y / N | N / N | N | N | N |
| GET `/clubs/{clubId}/wods/{wodId}` | Y | Y / N | TBD published detail / N | N | N | N |
| PUT `/clubs/{clubId}/wods/{wodId}` | Y | Y / N | N / N | N | N | N |
| DELETE `/clubs/{clubId}/wods/{wodId}` | Y | Y / N | N / N | N | N | N |
| POST `/clubs/{clubId}/wods/{wodId}/publish` | Y | Y / N | N / N | N | N | N |
| POST `/clubs/{clubId}/wods/{wodId}/duplicate` | Y | Y / N | N / N | N | N | N |
| GET `/admin/clubs` | Y | N / N | N / N | N | N | N |
| POST `/admin/clubs` | Y | N / N | N / N | N | N | N |
| PATCH `/admin/clubs/{id}` | Y | N / N | N / N | N | N | N |
| POST `/admin/clubs/{id}/owners` | Y | N / N | N / N | N | N | N |
| DELETE `/admin/clubs/{id}/owners/{userId}` | Y | N / N | N / N | N | N | N |
| GET `/admin/users` | Y | N / N | N / N | N | N | N |
| PATCH `/admin/users/{id}` | Y | N / N | N / N | N | N | N |
| GET `/admin/audit` | Y | N / N | N / N | N | N | N |

`PUB*` is a proposed default only: a disabled user may access public resources
without credentials, but sending a disabled bearer token must not obtain any
personalized data. Freeze whether such authenticated requests get 403 instead.
Username availability's anonymous access/rate-limit identity is unspecified.
Unlisted profile access for members/owners/admins versus strangers, archived
club capabilities, member WOD detail access, privileged list visibility and
disabled self-deletion require explicit contract decisions.

### Denial and cross-boundary oracle (AUTH-01…08)

1. Valid credentials lacking rights: proposed 403, or uniform 404 for concealed
   resources; missing/invalid credentials on protected routes: 401. Freeze exact
   status and RFC 7807 code in contract. No unapproved 2xx/304, redirect to a
   successful payload, mutation, audit side effect or sensitive error content.
2. Substitute B's `wodId`, request ID or user ID in A's URL; reverse A/B; use
   unknown/deleted IDs. Check parent-child ownership in SQL, not only path role.
   Repeat through filters, pagination cursors, conditional GET and idempotency.
3. Try role/admin/status/owner fields in request bodies, forged token role
   claims, query and headers. Database role lookup on every request prevails.
   Revoke owner/admin or disable account with token still valid; next request,
   including an ETag hit, must deny without stale privileged cache access.
4. Same permissions apply to every verb, status filter, page and bulk operation
   later introduced by contract. Automatically fail coverage if a contract
   operation has no matrix entry. Do not assume bulk approval/copy-week routes.
5. Owner member/request payloads contain username, display name, partially
   masked email and only necessary request data; no full email, other clubs,
   local training/GPS/results, identity claims or credentials.
6. Unlisted clubs never leak through directory search, cursors or cached public
   pages. Error/availability behaviour must not expose hidden membership lists.
7. Concurrent revocation/disable versus mutation needs a documented transaction
   boundary. Completed revocation must fence subsequent writes; overlapping
   operations need a consistent, auditable ordering, not blanket success.
8. Authorization precedes resource ETag/304 and idempotency replay. A formerly
   allowed response is never replayed to a different user or revoked caller.

Any unexpected allowed response to a deny cell or cross-account/club disclosure
is P0, including a 201/204 or 304 bypass, not only an unexpected 200.

## 4. Username and membership invariants (USR-01…10)

- Freeze normalization order: proposed trim, NFKC, invariant lowercase, then
  ASCII validation. `Ana`, `ana`, `ＡＮＡ`, and whitespace-wrapped variants
  resolve to `ana` in the same club. Test Turkish I, combining marks, Unicode
  whitespace, zero-width characters and confusables; characters not normalized
  into the permitted ASCII alphabet fail, never silently transliterate.
- Validate normalized length 3/20 boundaries and rejects 2/21, blank/null,
  punctuation first, spaces, slashes, emoji and unsupported characters.
  Allowed pattern: `[a-z0-9][a-z0-9._-]{2,19}` after normalization. Confirm
  whether original or normalized length is authoritative.
- Availability is advisory, not a reservation. Race availability success then
  another user's create: the loser receives the frozen conflict code
  (`USERNAME_TAKEN`), not 500, and no partially created membership.
- Two independent SQL connections create the same normalized username in A,
  using different request keys/users and a synchronization barrier. Exactly one
  active membership commits; one documented conflict; same test across many
  workers and retries. Same name in B succeeds.
- Race two usernames for the same user in A. Exactly one active membership,
  enforced independently of username uniqueness. Repeat create versus approve,
  reject versus re-request, cancel versus approve and removal versus re-request.
- Inspect migration metadata and test real constraint violations: unique
  `(ClubId, UsernameNormalized)` and unique `(ClubId, UserId)` restricted to
  PENDING/APPROVED. Azure SQL filtered-index predicates must be supported by
  SQL Server; a conceptual `Status IN (...)` requirement is not proof of valid
  DDL. If needed, equivalent per-column OR predicates or another reviewed
  invariant design must be documented and integration-tested.
- Both active statuses reserve names; REJECTED/LEFT/REMOVED release them.
  Keep terminal history without collisions; re-request creates the agreed
  history model. A NULL/anonymized terminal username must not block reuse.
- Database collation/length and API normalization agree; direct data-layer
  writes cannot bypass normalized-key integrity. Review normalized-column
  provenance because NFKC is not established by merely choosing a SQL collation.
- Rejection cooldown: default seven days, club-specific override, exact
  before/at/after boundary using UTC clock; `COOLDOWN_ACTIVE` with agreed retry
  instant. Rejected/left/removed statuses must not be accidentally conflated.
- Per-user limits: 10 membership requests/day, 60 availability checks/minute;
  boundaries, parallel workers, multi-instance deployment, 429/Retry-After,
  failed requests and idempotent retries counting policy require freeze.

## 5. Favourite invariant and races (FAV-01…07)

- First membership approval with null favourite sets that club; a later approval
  never overwrites an explicit valid selection. Two simultaneous first
  approvals leave exactly one valid favourite, with deterministic outcome or
  documented serialization, never an invalid/intermediate published state.
- NULL versus a club ID in PUT needs contract definition (explicit clear is
  unspecified). Try another user's club, pending/rejected/left/removed, owner
  without membership and nonexistent ID; no successful invalid favourite.
- Leave/cancel/removal and GDPR deletion transactionally clear the affected
  favourite. API snapshot and Home cannot retain a pointer to an ineligible
  membership after committed reconciliation. Archive/disable semantics pending.
- Race set favourite A versus removal/leave A; final state has no favourite A
  without APPROVED membership. Race removal A versus setting B: clearing A
  must not erase newly selected B (compare-and-clear, not unconditional clear).
- Race clearing favourite A versus approval B with auto-set: result must match
  a valid serial ordering; never drop B after it is legitimately auto-set.
  If B was approved before clearing A, default is NULL and a choose-favourite
  prompt, not an invented automatic fallback.
- Clarify “first membership” versus “any approval when favourite is null”:
  after first club ends and another membership already exists, do not silently
  auto-select it. A later new approval and manual clear need a frozen rule.
- Home shows only favourite club tracks, stable sort and club-local date.
  Switching favourites invalidates old cached Home state; 204 does not reuse
  another club's or yesterday's WOD. No favourite and no WOD have distinct UI.

## 6. Club-local dates and publication (TIME-01…06)

- Inject clock and IANA zone independent of device zone/locale. Europe/Madrid
  “today” changes at local midnight while device is America/Los_Angeles or UTC;
  include UTC-day disagreement, leap day, month/year rollover and invalid zone.
- Spring DST: Madrid 2026-03-29 has no local 02:30. Fall DST:
  2026-10-25 local 02:30 occurs twice. Contract must reject ambiguous/nonexistent
  publish times or require an explicit offset/disambiguation; never infer a
  device offset silently. Test both fallback occurrences if accepted.
- Date-only `Wods.Date` stays a calendar date, not midnight UTC. Scheduled
  `PublishAt` is an unambiguous instant; 23/25-hour local days are not `+24h`.
  Before/at/after publish instant: members see only published state.
- Time-zone edits with future schedules need an explicit keep-instant versus
  keep-wall-time policy; test published history and cache invalidation.
- Duplicate/copy-week dates use calendar-day arithmetic across DST, preserving
  chosen track/order. Define duplicate date/track collision policy.
- Date-range inclusivity, maximum range, ordering, delta cursor expiry and
  prefetch 30 days back/7 ahead need contract oracles. Repeated scheduler
  delivery and concurrent manual publish must not double-publish or duplicate.

## 7. WOD concurrency, HTTP and idempotency (WOD-01…10)

- GET returns opaque ETag derived from rowversion; edit with current If-Match
  advances version. Two owners read v1 then write: one commits; stale writer
  gets proposed 412 and cannot overwrite, publish or delete the newer data.
  Missing If-Match: proposed 428; malformed, weak and `*` handling must freeze.
- Cover PUT, DELETE, publish, scheduling and any PATCH/update operation. The
  requirement says If-Match on updates globally; explicitly settle club/user
  updates and action POSTs rather than testing WOD PUT alone.
- Conditional GET returns 304 only for authorized unchanged representations.
  WOD status, membership rights, favourite, time-zone/date, publication instant
  and query changes invalidate or partition ETags correctly.
- Every create POST has a contract-defined idempotency header. Replay same
  identity+operation+key+body returns the agreed original outcome and creates
  one resource/action/audit entry. Concurrent same-key requests, lost-response
  retries and cold-start retry use one durable result across API instances.
- Same key with different body gives proposed 409, not a second resource.
  Scope keys to principal, method and canonical route; cross-user/club replay
  neither returns private data nor suppresses legitimate independent requests.
- Freeze key format/length/TTL, in-flight conflict/retry, validation failure
  caching, retention and re-use after expiry. Replays must still reauthorize.
  Decide precedence of stale If-Match versus a completed idempotent replay.
- Publish/duplicate/approve/invite side effects must be exactly-once under
  retries, even if their HTTP action is not classified as resource creation.
- Schema-invalid workout never persists; transaction rollback leaves WOD
  version, publication state, audit and idempotency storage consistent.
- Cursor pagination has no duplicate/missing rows for a documented snapshot
  model; malformed or cross-user/club cursors fail safely. Errors are camelCase
  RFC 7807 with stable code and no SQL stack/identity/personal data.
- Freeze draft/scheduled/archived visibility on the shared GET WOD-list path:
  requirement lists the same operation for published member feed and owner
  management. One OpenAPI operation must describe role-dependent behaviour.

## 8. Invitations, privacy and missing operations (FLOW-01…08)

- Existing-user ownership grant and unknown-user invite tested separately;
  normalized email policy, expiry, invite status and delivery outcome visible
  only to authorized admins. Store token hash, not raw invite token.
- Invitation completion is missing from the supplied endpoint list: Lead must
  define acceptance, listing/status, resend/revoke if supported, identity/email
  verification, callback/deep-link and error contracts. Do not invent a route.
- Future acceptance cases: intended verified identity succeeds once; wrong
  identity, anonymous, disabled user, tampered/expired/revoked token fail;
  replay and two simultaneous accepts grant one owner. Revocation/archive
  races, preexisting owner and signing up during grant delivery stay consistent.
- End-to-end admin create → invite → real owner sign-up/accept → publish →
  approved member visibility is BLOCKED until invitation completion is specified
  and tenant/email/dev environment exist. A mocked acceptance is not E2E.
- GDPR export is required but has no route, format, delivery/auth or lifecycle
  specification. Define self-service request/retrieval/expiry and any asynchronous
  status/download/cancel operations before adding them to the matrix. Test
  self-only, no other users' data, no token leaks, reauthentication if required,
  account-switch access, expired download and concurrent delete/export.
- DELETE `/me` exists, but identity-provider erasure, SQL anonymization,
  ownership/admin dependencies, invites, memberships/usernames, favourite,
  audit pseudonym, blob/cache/idempotency cleanup, backups, retention and
  completion/status/SLA are unspecified. No assumed hard delete or guaranteed
  synchronous completion. Disabled users need a privacy-request recovery path.
- Delete completion prevents JIT provisioning from resurrecting deleted data
  via a still-valid token or pending worker. Late sync/export results cannot
  repopulate caches. Audit retains pseudonymous linkage without retaining
  email, username, request messages or identifying DetailsJson.
- Verify PII absent from telemetry, errors and invitation logs; export covers
  stored personal data consistently with documented retention. Privacy notice
  and consent language EN/ES, EU residency and deletion proof require review.

## 9. Android cached/offline and account isolation (OFF-01…12)

- Never signed in/API down: existing offline library, local profile, logging,
  Home/history/calendar, GPS, summary and sharing still work. Profile sign-in
  entry remains; online navigation is capability/account gated.
- Signed in offline after successful sync: retain entitled cached data with
  “Offline · last updated …” label. Empty cache has a truthful empty/offline
  state. API timeout, DNS/TLS errors, 5xx and SQL monthly-limit pause must not
  block local functionality or erase data.
- `/meta` on startup and every six hours, feature flag/min-version effects,
  unknown fields and malformed payloads; `/meta` never opens SQL, even during
  cold start or monthly exhaustion. Define whether fresh signed-in offline
  sessions may use previously cached capabilities.
- WorkManager connected constraint, app-open/pull-refresh triggers, backoff,
  process restart, cancellation and duplicate jobs cannot duplicate memberships,
  local copies or results. Exhausted retries visibly recover on next valid sync.
- Cache namespaces include stable issuer/tenant/subject identity, not display
  name/email. Sign out A, sign in B, token refresh, reinstall/restore and account
  relink never show A's private memberships/WODs to B.
- Cancel/fence A's in-flight sync, observers, workers, queued writes, ETags,
  cursors and image/cache requests on account switch. A late success must not
  enter B's Room rows/UI. Same tests with cached 304 and idempotent retries.
- Fresh server revocation/removal/disable clears protected online caches/Home
  according to a frozen policy; offline revocation cannot be detected until
  reconnection. Explicitly decide offline retention/TTL and user disclosure;
  do not claim immediate remote revocation while airplane mode is enabled.
- Preserve preexisting local profile/history/GPS during link, sign-out and
  online deletion per explicit ownership policy. The attachment's “earlier
  account-link spec” was not provided; merge/collision/deletion and locally
  copied club-workout ownership are blockers, not assumptions.
- Add to library copies workout plus `sourceClubId/sourceWodId/sourceVersion`,
  works offline, deduplicates simultaneous taps and retries, remains immutable
  after remote edits/deletion and can start timer/log locally. Decide dedup by
  source WOD versus version; never silently overwrite a local copy.
- Direct club-WOD logging stores the same source reference without duplicate
  sessions or changed local scoring. Units affect display, not canonical loads.
  Home displays only favourite club; device midnight must not substitute for
  club-local day. Stale yesterday data must be labelled, not called today's.
- Poll membership approvals/rejections on sync with one correct banner;
  pending cancellation races resolve against server state without lost data.
- API-down regression reruns the existing suite on the candidate, not just
  baseline counts. Preserve known Compose/capture failures as failures and
  retain baseline physical/device/locale/golden gates; no waived tests.

## 10. Seed and shared workout schema (DATA-01…06)

- Lead defines whether `WorkoutJson` is one `workouts[]` entry or an envelope,
  plus movement catalog resolution and schema evolution. Seed root contains
  `schemaVersion`, `units`, `scoreTypes`, `movements`, `workouts`; scoreType is
  per block, not a presumed top-level field. Do not author a guessed schema.
- Validate **all 135** existing entries against the frozen shared schema and
  Android parser/round-trip representation. Include repScheme-based Fran,
  explicit reps (Grace), intervals, timed/distance/calorie/load blocks,
  mixed blocks, sex-specific Rx loads, optional fields and catalog references.
- Negative fixtures: missing blocks/items/required format or scoreType,
  unsupported enums/movement/schema version, invalid numeric bounds, wrong
  type/units, mismatched rep schemes and invalid measure-specific fields.
  Freeze unknown-field compatibility, maximum payload/depth/count limits;
  rejected payloads leave no writes. Do not reject valid library variants.
- Demo seed: one club, one owner, three members, 14 club-local dates of WODs
  sourced from the library; credentials/PII synthetic, no production admin
  accidentally seeded. Freeze membership/status/track/date-anchor choices.
- Seed/migration reruns are idempotent and preserve existing users/local data;
  foreign keys, username/favourite invariants and ownership remain valid.
  Scheduled versus published fixtures support date and visibility tests.
- Library → Admin preview → API storage → Android timer/log/copy preserves
  blocks, order, measure fields, scoreType, loads and source version with no
  lossy flattening or double unit conversion.

## 11. Remaining E2E, operational and UI acceptance

- Admin web: role-aware navigation never replaces server auth; club switcher,
  search/pagination, masked member data, confirmations, optimistic rollback,
  visible-tab-only 60-second request polling, WOD editor preview, EN/ES,
  light/dark, tablet and WCAG 2.1 AA keyboard/screen-reader/contrast checks.
- Android E2E: request → owner approval in web → real sync → favourite Home
  WOD → offline local copy → timer/log. Include rejection/cooldown, cancellation,
  remove/leave, switching favourite/account and retry after outage.
- Paused SQL: measure first request against a contract/runbook-defined retry
  budget, web waking-up state and Android cached fallback. Verify `/meta` and
  cache hits don't keep SQL awake; idle connection settings/real auto-pause,
  monthly exhaustion and recovery require Azure evidence.
- Verify managed identity least privilege, migration identity separation,
  allowed/disallowed CORS origins, token failures, no secrets, EU location,
  telemetry cap, budget alerts and 70% SQL allowance alert with infra/security
  owners. Browser CORS success is not authentication proof.

### Explicit expected failures (negative oracles, not executed results)

| Condition | Expected result pending contract freeze |
| --- | --- |
| Missing/invalid JWT on protected endpoint | 401 problem details, no protected data or mutation |
| Wrong role, other club or disabled account | 403 or consistent concealed 404; never 2xx/304 |
| Invalid normalized username/workout/date | Contract 4xx validation code; zero partial writes |
| Reserved username / duplicate active membership | Conflict with stable code; one winning committed row |
| Re-request before cooldown | `COOLDOWN_ACTIVE`; eligibility instant defined |
| Stale/missing WOD If-Match | Proposed 412/428; no lost update |
| Idempotency key reused with changed body | Proposed 409; no duplicate action or leaked result |
| Rate exceeded | 429 with retry guidance; limits atomically enforced |
| No eligible favourite / today's WOD absent | Contract 204 for today endpoint; truthful empty state |
| Invite/export completion routes absent | BLOCKED coverage/E2E, not expected-success or skipped pass |
| API/SQL unavailable | Recoverable online failure; offline local data remains usable |
| Invalid/expired/revoked invite or foreign export | Denied; no role grant or personal data |

Release requires zero open P0/P1 defects and explicit Lead/QA/security approval.
P0: auth bypass, cross-club/account leak, data loss. P1: wrong WOD, uniqueness
violation, unrecoverable sync. P2/P3: noncritical UI/polish. Missing specs and
resources remain blockers even with zero observed defects.

## 12. Contract reconciliation / unresolved checks

1. Freeze operation IDs, schemas, exact success/errors, authorization and
   resource concealment; reconcile every matrix row to the new contract.
2. Decide anonymous availability, disabled public/self-privacy access,
   unlisted/archived access and shared owner/member WOD GET/detail semantics.
3. Specify invitation completion/status lifecycle and GDPR export route(s);
   complete DELETE semantics, identity erasure, retention and completion proof.
4. Freeze username normalization order/length, supported SQL filtered uniqueness
   DDL, active membership history/cooldown/rate-limit boundaries.
5. Freeze favourite auto-set after later approval, null clear, removal races,
   disabled/archive effects and account-link/local data ownership policy.
6. Freeze If-Match coverage, idempotency scope/TTL/replay precedence,
   cursor/delta/ETag privacy and error codes.
7. Freeze DST scheduling ambiguity/time-zone edits, range/date/track rules,
   seed anchor and workout envelope/catalog/schema compatibility.
8. Supply dev Azure/SQL/Entra/email identities, permission to execute phases,
   cold-start budgets and controlled E2E fixtures. Until then all live checks
   remain NOT RUN; historical Android gates are not newly signed off.
