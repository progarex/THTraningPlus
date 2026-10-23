# Single-origin migration test plan

Role: QA Engineer / Migration Lead.
Date: 2026-10-22.
Status: Written in P0, before new application implementation.

## 2026-10-23 transport rearchitecture plan (before implementation)

Producer: QA Engineer / Lead Architect.
ADR 0019 supersedes the shared bearer/browser-refresh expectations below.

- Exercise every `/api/app/v1` route, unknown paths and malformed JSON with
  missing, invalid and revoked keys; require 401 APP_KEY_INVALID/APP_KEY_REVOKED
  before route validation, user authentication or database calls.
- Verify both active keys during rotation, the two-key limit, shown-once
  creation, immediate same-process revocation, last-use metadata and HMAC-only
  storage. Scan logs and the built SPA for secret leakage.
- Valid key plus version below minimum gives 426 APP_UPDATE_REQUIRED.
- Cold/empty cache fails closed; `/status` never loads SQL. Lazy cache refresh
  occurs only on other requests, with the ten-minute bound. Status shape,
  configuration update and restart behavior need explicit tests.
- All web API business operations require opaque SQL sessions; Android keys
  and JWTs alone are not web credentials. Test HttpOnly/Secure/SameSite=Strict,
  hashed ID storage, 12-hour sliding inactivity and server-side logout.
- Exact Origin on web login; authenticated writes require matching
  session-bound X-CSRF-Token. Reject missing/wrong tokens and missing,
  untrusted or null Origin before mutations. No web registration.
- Web boot uses GET /me; no access/refresh JWT is stored in browser state.
  MEMBERs see Android guidance in EN/ES, not club administration.
- App refresh accepts app key plus refresh token without an access JWT,
  rotates atomically and revokes the family on replay.
- Login failures/lockout/password changes produce password-free AuthEvents.
- Extend the endpoint/role matrix to separate web and app prefixes and all
  newly required endpoints; implemented-route tests are not full target coverage.

Real SQL, Azure, device/offline regression and the 48-hour measurement remain
unexecuted until their actual environments and prior phase gates are ready.

## Evidence levels

Record static/type/build, unit, real HTTP, real SQL, browser, Android, deployed
E2E and time-based observations separately. Skipped/unavailable SQL tests are
not passes. The owner declined installing a local database; continue independent
work and prepare the SQL CI lane without substituting a fake runtime database.

## Authentication

- Registration creates MEMBER only; reject extra privilege fields.
- Username normalization/length/format/uniqueness; passwords at least ten
  characters, common-password rejection, Argon2id hashes and no plaintext logs.
- Wrong and unknown user yield the same response; equivalent-cost verification.
- Ten failures cause fifteen-minute lockout; IP and username limits are bounded.
  Do not trust arbitrary X-Forwarded-For without a verified proxy contract.
- Fifteen-minute signed JWT validation: signature, issuer, audience, expiry and
  current database account/role/session state.
- Thirty-day refresh token hash storage, atomic rotation, reuse/family revocation,
  concurrent refresh behavior, logout and password/status-change invalidation.
- Browser tokens stay out of persistent JS storage; refresh cookie has correct
  HttpOnly/Secure/SameSite/Path flags; exact Origin validation, including rejection
  of null/untrusted origins. Native body-token flow does not leak into browser
  responses solely because of a spoofable client-type header.
- Forced-change session allows change-password/logout only. Admin owner creation
  returns a temporary password once; failed delivery is recovered by explicit
  reset, not reversible credential storage.
- Bootstrap CLI has no default credentials and is not a public route.

## Endpoint/role matrix

Exercise every new endpoint as anonymous, member, own-club owner, other-club
owner and admin, plus disabled, expired, revoked and must-change users.
Roles are read from SQL for each request; ownership/membership checks scope all
child IDs to their club. Owner password reset cannot take over an admin/owner.
No broad global member-management UI is introduced.

## Business rules and real SQL tests

- Filtered uniqueness for PENDING/APPROVED handles and active user/club requests.
- Case/Unicode variants; exactly one winner in concurrent reservation.
- Release handle on reject/leave/remove; seven-day cooldown; ten requests/day.
- Favourite requires approval, is set on first approval and clears on exit.
- Published/scheduled visibility by server UTC; unpublished items restricted.
- WOD canonical schema: all 135 prescriptions and nested/score/unknown-field
  negative fixtures; score-specific editor fields and valid generated payloads.
- Rowversion/precondition/conflict and transaction/retry behavior.
- Favourite-club local-date WOD across DST and IANA/SQL-time-zone boundaries.
- Logo WebP signature, dimensions/decompression bound and 100 KB limit; cache
  headers cannot expose an inaccessible club's image.
- Account deletion anonymizes personal data, ends memberships and revokes access
  while preserving pseudonymous audit/source references.
- Schema migrations and scripted data import are repeatable; runtime identity
  cannot perform DDL or grant application privileges.

## Same-origin application and UI

- One production artifact serves SPA, immutable hashed assets and `/api/v1`.
- Root is login-first; authenticated role-specific navigation only; API 404s
  are never replaced by SPA HTML.
- CSP/HSTS/nosniff/referrer policy, no inline/eval allowances, no open CORS.
- EN/ES, light/dark, keyboard/dialog/confirmation behavior, desktop/tablet and
  WCAG 2.1 AA checks.
- No removed audit/analytics/global-member UI; owner club switch remains scoped.
- Status shape includes status/version/minAppVersion/features/serverTime and
  succeeds without SQL configuration, connection creation or dependency probes.
- Starting-up state has bounded backoff; credential writes are not blindly
  retried after an ambiguous response.

## End-to-end

1. Bootstrap admin through approved CLI.
2. Admin creates club and owner.
3. Owner changes temporary password, uploads logo and publishes canonical WOD.
4. Android member registers, checks/reserves handle and requests membership.
5. Owner approves in the same-origin SPA.
6. Android refreshes; favourite Home WOD matches club date.
7. Add WOD to local library with source metadata; use it offline.
8. Refresh/logout/change password/account switch preserve cache isolation.
9. Existing local profile/results/PR/GPS/share survive upgrade and API outage.

## Free-tier, migration and teardown gates

- No SQL from status, static delivery, health/keep-alive requests.
- Release idle connections quickly (minimum pool size zero).
- Cold app/SQL start fits the approved retry budget; quota errors are explicit.
- Observe actual F1 CPU/bandwidth and RG costs for 48 hours; no instant sign-off.
- Compare exported/imported row counts and checksums.
- Take both .bacpac and table JSON/CSV exports, test-restore locally, and verify
  redacted configuration before any teardown approval.
- Human approves the exact teardown plan in writing after P3; only then remove
  approved locks/delete old RG and inspect dependency/orphan evidence.
- Confirm new RG inventory is exactly the approved minimal set and team writes
  stayed within permitted scopes.

No open P0/P1 defects, actual QA evidence and separate security review are required
for release. Cloud deployment, 48-hour observation and teardown are not implied
by a successful local build.
