# Replacement-stack acceptance plan

Role: QA Engineer / Lead Architect.
Date: 2026-10-22.
Status: **P0 plan only; no replacement-stack tests executed.**

This plan is written before P1. The owner selected database username/password
and a single ASP.NET Core API without DAB through ADR 0017. Hosting remains
blocked until the strict EUR 5 ceiling requirement is demonstrated. DAB-specific
checks below are retained as conditional research history, not the chosen build.

## Gate 0: scope, contract and test safety

- Record the exact approved RG-only deployment identity and effective scope.
- Inventory/cleanup approval is separate from permission to deploy.
- Preserve the existing Android local profile, results, PRs, library and GPS.
- Use isolated, explicitly marked fixtures and a separate approved SQL test
  database for schema/destructive/race tests. No test silently provisions one.
- Generate credentials in memory; never commit/print passwords, bearer tokens,
  database credentials or raw personal data. No default/first-user admin.
- Prove the authoritative generated client contract matches the selected running
  implementation. Do not rename the old Functions OpenAPI as DAB output.
- Retain a restorable pre-cutover data export and test restoration separately.
  A successful export alone is not a restore test.

## Gate 1: authentication and current authorization

Test ordinary registration, normalized login, wrong and unknown credentials,
account lockout, shared rate limits, password-hash upgrades, session expiry,
logout/revocation, disabled users and account switching. Responses must not
enumerate account existence through credential failures.

If DAB/custom JWT is selected, additionally prove supported issuer/discovery/
JWKS/audience/signature/lifetime behavior and exact scalar/array SQL session
context encoding. A forged `X-MS-API-ROLE`, unsigned JWT or caller-provided
user/role/session parameter never grants authority. A valid-but-revoked token
must not retain access until its nominal expiration.

Test current SQL session/status/role checks before reads, writes, conditional
responses and idempotent replays. Verify browser reload/process death behavior
matches the approved token-storage design; no sensitive cache crosses accounts.

## Gate 2: SQL RLS/procedure matrix

For every exposed view/procedure, exercise anonymous, active unrelated user,
approved target-club member, own-club owner, other-club owner, administrator,
disabled user and revoked session. Fixtures isolate roles, then add overlap
cases deliberately.

Public listed ACTIVE club projections are intentionally cross-club readable.
That is not a bypass. Private memberships, pending requests, drafts, user
contacts, audit and unlisted clubs require the exact allowed relationship.

- Runtime credentials cannot perform DDL, change authorization helpers/policies,
  impersonate arbitrary callers, rewrite audit or directly mutate base tables.
- Only the trusted service/DAB connection supplies caller context. No exposed
  procedure lets clients set it or supply the actor identity.
- Actor identity and target user/club identifiers are distinguished; every
  child lookup is scoped to its club.
- Verify pooled connections cannot inherit another request's context.
- Verify views, joins, counts, filtering, pagination, errors and exports cannot
  bypass RLS or reveal private existence.
- Direct table writes are denied; procedures fail closed and audit atomically.
- SQL identity helper functions have no side effects. JIT user creation is an
  explicit authenticated procedure, not DML inside a scalar UDF.
- Check last-active-admin protection, owner revocation, archived clubs and
  status changes without relying solely on stale JWT role claims.

Unexpected private cross-club access, escalation, data loss or unauthorized
outside-RG changes are P0 defects.

## Gate 3: business invariants

- Username ASCII format and club-local uniqueness: case/NFKC variants, two
  simultaneous reservations (exactly one wins), same username in different
  clubs, release on reject/leave/remove, cooldown and ten requests/user/day.
- Unique active user/club membership; concurrent approval/rejection/leave.
- First-ever approval/favourite, explicit clearing, re-approval and subsequent
  joins: resolve the attachment's differing “if none” wording before tests.
- Favourite requires approved membership and clears on leave/remove/archive.
- WOD rowversion preconditions, stale edits, duplicate/copy-week transactions,
  idempotent retries, publishing/scheduling and no member draft visibility.
- Validate all 135 canonical prescriptions plus negative schemas, nested blocks,
  score-type/measurement combinations, unknown fields and malformed payloads.
  `ISJSON` alone is not JSON Schema validation.
- Club time zones and DST/date boundaries, with an explicit validated
  IANA/SQL-time-zone mapping if the selected SQL implementation requires one.
- Logos: byte limit, actual WebP content/type, metadata/pixel limits and
  permissions. Client resizing does not replace server/database validation.
- Owner invites cannot match an unverified/ambiguous email. Password accounts
  need an approved verification/delivery design before enabling invitations.
- Account erasure removes/anonymizes personal data and memberships, revokes
  sessions and preserves pseudonymous audit without deleting unrelated data.

Broken business rules or unrecoverable sync failures are P1 defects.

## Gate 4: native/web end-to-end and offline regression

1. Explicitly bootstrap an identified admin through the approved operator path.
2. Admin creates a club and grants an owner through the real web UI/API.
3. Owner publishes a canonical WOD in the selected club.
4. Android discovers the same real club, reserves a username and requests entry.
5. Owner approves in the web UI.
6. App syncs; favourite-club Home shows the correct local-date WOD.
7. Add WOD to the local library and use it with connectivity disabled.
8. Account switch/revocation never exposes another user's private cache.
9. Run the full existing Android regression with online endpoints unreachable.
10. Confirm local profile/results/PR/GPS/share data survives install and cutover.

Existing deterministic UI/unit results are baseline evidence only, not a pass
for these replacement-stack end-to-end cases.

## Gate 5: cold starts, costs and cleanup

- Both container(s) and SQL idle; first real action succeeds within the approved
  approximately 60-second backoff budget with an accessible waking-up state.
- Static `meta.json` never queries SQL or the data service. Probes are SQL-free.
- Observe actual SQL auto-pause over 24 hours of light use; ensure no pings,
  warmers or sync jobs more frequent than six hours keep it awake.
- Measure seven actual days of RG costs, including lag, currency and shared
  free-allowance assumptions. A budget alert is not a hard spending cap.
- Cutover and restoration/rollback are verified before any deletion approval.
- Approved staged cleanup preserves data for the seven-day cool-off; report
  actual resources deleted, evidence and post-cleanup dependencies.
- Audit the team's write operations against the exact RG boundary without
  changing subscription-level policies or scanning unrelated workloads.

## Release evidence

P4 requires a complete matrix, real E2E/offline results, scoped activity evidence,
approved cleanup report, measured cost window and separate QA/security sign-off.
No blanket “all green” is allowed while any P0/P1 remains open or a time-based
observation is incomplete.
