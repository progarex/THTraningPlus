# P0 handoff — single-app code inventory

**Producer:** CodeMigrationEngineer  
**Date:** 2026-10-22  
**Status:** source inventory delivered; Lead P0 completion, QA approval and cloud inventory are **not asserted**.

## Deliverables and boundary

Detailed path-level map, extension census, canonical hashes and implementation gaps: [`docs\migration\code-map.md`](..\migration\code-map.md).

Read supplied **447-line Pasted text #1.txt** in full and inspected actual `apps\admin-web`, `apps\android`, `backend\azure`, `contracts`, `infra\azure`, their directly referenced assets and existing workflows. Modified **only** this handoff and the code map. No source edits/deletions, builds, installs, tests, cloud calls, API probes, ADB, commits, reset or revert. Existing large dirty worktree is not a clean baseline; no cleanup is authorized.

**Latest user direction takes precedence:** local DB setup was declined; upstream command/service/path checks confirmed no Docker/SQL available. Do not install them or use/proxy old Azure SQL. Finish P0 artifacts now; after the Lead marks P0 complete, proceed with P1 local code/builds and non-SQL tests. SQL executions and restore tests remain **explicitly unverified**. User indifference to the old RG neither approves teardown nor waives backups; keep it read-only, and do not make its deletion a prerequisite for new local development. The ≤€5 hosting/cost proof blocks **P2 deployment**, not P1 local builds.

The bounded census is **284 files**: SPA 41, Android 180, Azure backend 34, contracts 9, Azure IaC 20; excludes dependencies, SDKs, caches, build/publish output and logs. Full per-extension counts and exact counting boundaries are in the map. This is not a thousands-of-generated-files inventory.

## What the next team can actually reuse

| Finding | Implementation evidence | Handoff |
| --- | --- | --- |
| React/Vite ES–EN SPA | `apps\admin-web\src\Management.tsx`, `Programming.tsx`, `ui.tsx`, `i18n.tsx`, `workouts.ts` | Port club CRUD/archive, request approval/rejection, members/search/remove, scheduling/library picker, confirmation/paging/date helpers. Existing web WOD editor is **raw JSON**, not a finished conditional movement-row builder. |
| Canonical seed/schema | `assets\opentraining_workout_library.json`; `contracts\workout.schema.json`; scripts derive OpenAPI/validate 135 fixtures | Read-only parse confirms **135 workouts, 66 movements**. Preserve source files and semantic rules; Ajv shape validation alone is insufficient. Hashes recorded in map; validation scripts were not executed. |
| SQL business rules | `backend\azure\migrations\001_clubs_schema.sql`; `Memberships.cs`, `Wods.cs`, `ClubsService.cs`, `SqlStore.cs` | Port filtered active-handle/user uniqueness, transactionally enforced cooldown/daily limit, favourite transitions, DB-fresh permissions, WOD visibility/scheduling/local date and idempotency/preconditions. Not every API rule is independently constrained in SQL. |
| Brand assets | `apps\admin-web\scripts\brand.mjs` references root SVG/font/OFL originals | Keep shared originals and licenses; target brand colours need adjustment. Preserve historical Flutter consumers. |
| Offline Android | Kotlin canonical model, Room transactional seed, domain rules, local workout/session/GPS/share/history features | Retain offline modules and Room data. Extend only online/account/source metadata. No destructive seed/profile migration or blanket Android rewrite. |

## Critical gaps: do not report these as done

1. **Backend is still .NET 10 Functions v4**, not Node. `PasswordAuthentication.cs` uses IdentityV3 PBKDF2 (210,000 iterations), one-hour opaque hashed bearer sessions, five-failure lockout and global/account throttles. Registration minimum is 12; username maximum 32. Target needs Argon2id/common-password check, 3–30 usernames, ten-failure/15-minute lockout, trusted-IP plus username throttling, **15-minute JWT / 30-day rotating hashed refresh**, family replay revocation and all password-change/reset flows.
2. **No target role/owner lifecycle:** current `IsPlatformAdmin` plus `ClubOwners` and verified-email owner granting are not `ADMIN / CLUB_OWNER / MEMBER` accounts, admin-created temporary owner passwords, must-change or scoped resets. Need new Users/role/session schema, CLI admin and migration/reset policy.
3. **SPA is not target shell/session:** memory-only access state is useful, but no secure refresh cookie/Origin checks, forced-change screen or login-first route contract. `config.ts` defaults to a separate Function URL; old audit/global-users/setup navigation must not leak into the simplified target.
4. **Status exists only as old `/meta`:** cheap metadata is DB-free in the inspected service, but exact `/status` response and paused-SQL verification are absent. Conditional reads currently return 304 only for anonymous public requests; target authenticated WOD/logo ETags need work.
5. **Logos/GDPR are placeholders:** old service explicitly returns 503 for logo-upload/privacy operations. SQL logo bytes, browser ≤100 KB WebP resize, cached logo response and actual `DELETE /me` must be implemented.
6. **Android is partial online integration:** public directory/detail/cache age and username/password account UI exist. `ClubsScreen.kt:160–162` explicitly says joining, memberships, favourite and WOD actions are unavailable. No Keystore refresh storage, refresh/change-password, status/6-hour gate, authenticated sync, favourite/today WOD card or provenance-preserving Add to library was found in bounded source. Existing WorkManager session backfill is not online sync.
7. **Do not invent deletion paths:** actual SWA config is `apps\admin-web\public\staticwebapp.config.json`; Functions and Entra middleware/scripts exist. No DAB-named or Container-Apps-named config/source was found in the bounded sets; no active MSAL implementation found in inspected Android source. Those absences are bounded, not repository/cloud-wide guarantees.
8. **CI is not target proof:** existing `admin.yml` builds historical Flutter `apps\admin`; `backend.yml` tests PostgreSQL. Android CI declares unit/lint/build and device tests, but this inventory ran nothing. `apps\web` did not exist at inspection.

## QA plan inputs and required proof

QA owns the written test plan. These are concrete coverage requirements and proof gaps, not execution results.

| Priority / local proof | Existing basis | Required new evidence before local retirement |
| --- | --- | --- |
| P0 authorization: each endpoint × anonymous/member/own-owner/other-owner/admin | DB reauthorization and SQL club-boundary/revoked-owner tests | Explicit expected status/body matrix, no unexpected success, new role model, ownership/member revocation on every request, forced-change account denied everywhere except allowed change/logout flow. Do not trust JWT/client role alone. |
| P0 auth/token lifecycle | `PasswordTests.cs`, `SqlIntegrationTests.cs`, SPA `auth.test.tsx`, Android `PasswordAccountTest.kt` | Argon2id/no plaintext/log leakage, generic unknown/wrong errors, tenth-failure lock, IP spoofing denial, 15m/30d expiry, rotation concurrency, replay revokes family, logout/reset/disable revocation, secure strict cookie + Origin rejection and Android encrypted-store restart/device-key failure handling. Old opaque-token assertions must be replaced, not called compatible. |
| P0 database race/permission rules | Existing SQL tests for direct filtered indexes, concurrent first approvals, revoked-owner replay | Real **local SQL Server**, distinct migration/runtime identities, non-skipped tests: case/NFKC handle conflict; two concurrent reservations exactly one succeeds; release after reject/leave/remove; one active request; 7-day rejection and daily 10 limit; favourite set/clear; WOD publication/DST/local-midnight boundaries. |
| P1 canonical/builder | Six SPA test files, contract fixtures, Kotlin domain rules and seed tests | All 135 fixtures and semantic negatives across schema/Zod/Android; movement-measure and score/format validation; web conditional-field editing and schedule/time-zone UI; stable IDs/units and no unknown JSON properties. |
| P1 browser journey/accessibility | Existing App/Management/Directory Vitest tests and confirmation primitives | One-origin browser: admin creates club/owner → owner forced change → WebP logo ≤100 KB → WOD publish; ES/EN, desktop/tablet, keyboard/focus/contrast WCAG 2.1 AA, destructive confirmation, temporary-password show/copy once, cold-start retry. |
| P1 Android journey/offline | 44 test-directory files, account/public cache tests and existing instrumented offline/seed/GPS/Studio tests | Local API register → handle/join → approval → sync/favourite/today → Add to library retaining source. Full existing suite with API unreachable; no lost local profile/results/GPS/share data. Test cache age, minAppVersion gate, ETags, open/pull sync and periodic interval ≥6 h, expired/offline token behaviour. |
| P1 package/status | No `apps\web` package yet | Node 24 one package/one build/one ZIP inspection; same-process `/` and `/api/v1/*`, API errors not SPA HTML, hashed static caching/security headers, DB-spy proof `/status` never opens SQL; local cold-start and SQL-resume retry budgets. |
| P2/P3/P4/P5 external gates | No cloud operations performed by this engineer | Cloud/QA verify owner-created RG/RG-only identity, current F1/free-SQL availability/quotas and costs, paused-SQL `/status`, 48 h observation, Activity Log scope, verified backup restores, written full old-RG teardown approval, deletion verification and final QA/Security/runbook sign-off. |

**Existing tests are not green-run claims.** Real-SQL C# facts skip unless all three opt-in settings are supplied and both identities point to the same `clubs_test_*` database. Local successor CI must report missing DB configuration as an explicit **unverified SQL gate**, not a silent green skip or fabricated pass. Non-SQL P1 lanes can continue independently; do not require SQL installation to build them. Never run old live integration scripts/tests during P0 or substitute the old Azure DB for declined local infrastructure.

## Sequencing and ownership requests

1. **Lead:** accept/reconcile this bounded map with Cloud inventory and QA plan; explicitly mark P0 complete before any P1 code/build. Resolve legacy account reset/import versus owner-approved test-data fresh-start ADR; define account/handle normalization limits and singular-role/ownership mapping.
2. **Backend + Database:** after Lead P0 completion, implement one `apps\web` package with Node 24/Fastify/Zod and SQL Server-compatible migration/data-access source; preserve schema/business semantics, build new roles/Argon2id/JWT/refresh/forced-change/password-reset first, then clubs/WODs/logos/deletion/status. Run non-SQL builds/tests; retain explicitly unverified constraints/transaction integration tests for a future approved database environment. No Docker/SQL setup or Azure-old-DB surrogate.
3. **Frontend:** port React flows/assets/i18n; build missing score-aware builder and reduced owner/admin workflows, login-first/forced-change/cold-start and secure browser refresh. Do not copy old cross-origin CSP/API defaults.
4. **Android:** keep offline architecture, replace one-hour session with Keystore-backed rotating tokens; add actual authenticated club/WOD workflows and separate source metadata for local copies. Canonical model rejects arbitrary added fields.
5. **QA:** own written matrix/E2E/offline/restore proof, distinguish unit mocks from SQL/device/browser results, and block unexpected authorization success as P0.
6. **Cloud/FinOps + owner:** separately own P0 live inventory and later new RG/identity/deployment. Old IaC shows Functions/SWA/storage/Insights, not an authoritative live resource list or cost. The owner creates the new RG and grants only new-RG-scoped deployment identity; no tenant/subscription-scope changes. Verified allowed hosting/free-SQL feasibility and ≤€5 cost gate P2, not P1. Do not execute old identity scripts; tenant/DNS/outside-RG work remains human-owner-only and belongs in the Lead/Cloud outside-scope handoff.

## Removal and phase locks

**P0: delete nothing.** **P1:** after the Lead opens build work and the replacement's local build, SQL, browser, package and offline proofs are recorded, produce a precise removal diff for directly replaced Functions host/project, old SPA/SWA wrapper and replaced Entra/old-deployment source. Obtain owner-of-path coordination; do not blanket-delete `backend\azure`/`infra\azure`, shared contracts/assets, historical Flutter apps/workflows, caches or unrelated dirty files. Do not remove old tests/rules until equivalent assertions are proven.

**Source retirement is not cloud teardown approval.** P2 requires human-created new RG, RG-scoped deployment identity and verified ≤€5 allowed-resource feasibility. P3 requires 48 h observation. P4 requires successful P3, SQL `.bacpac` **plus** scripted per-table JSON/CSV exports **test-restored locally**, redacted app/config backup, and written human approval of the complete old-RG teardown plan. Because setup was declined, database execution/restore proof is unverified; the old RG remains read-only and retained. “I don't care about the old resource group” is not itemized approval or a backup waiver. Do not block P1 local work on old-RG deletion. P5 closes only with cost/runbook plus QA and Security sign-off. This handoff grants none of those approvals.
