# Workout insights and GPS upgrade

Producer: Engineering Lead / QA.
Date: 2026-10-23.
Status: local upgrade implemented and verified; not a platform release approval.

## Evidence rules and baseline

The worktree already contains extensive Android/web changes. Preserve them and
all existing profile/result/draft/route data. Canonical seed assets remain
unchanged. No cloud provisioning or SQL acceptance is part of this upgrade.

Initial local Gradle `:core:domain:test :feature:gps:testDebugUnitTest --offline`
succeeded but test tasks were UP-TO-DATE. This is cache/build evidence, not
a freshly executed test count. No device was connected initially. An isolated
read-only API35 emulator is being prepared; physical-device claims remain open.

## Engineering status matrix (before this upgrade)

| Priority | Surface / status | Evidence | Action / acceptance |
| --- | --- | --- | --- |
| High | Local profiles/results: implemented, demographic extension missing | `TrainingLog.kt`, `ProfileScreen.kt`: name, Rx preference, optional weight, result profile snapshot | Add nullable metabolic inputs independently of Rx; old JSON/migrations and result snapshots preserved |
| Medium | Library/builder/score logging/PR/history: implemented, insight metadata missing | Existing model/domain/workout UI and historical Android reports | Add sidecar movement mapping and result estimates without changing score semantics or seed IDs |
| Medium | Timers: partially implemented/unverified against full feature spec | GPS active/moving counters and score-specific logging exist; no fresh full timer acceptance | Preserve existing timers; do not infer energy duration from prescriptions or a save timestamp |
| Medium | Sharing/offline persistence: implemented candidate, broader acceptance open | Existing share/Room tests and `share-studio-gps-verification.md` | Preserve private route projection, offline rendering, no new result/route upload |
| Medium | GPS recorder/recovery/permissions: implemented candidate | Domain engine and foreground service; baseline cached tasks pass | Re-execute affected tests; physical OEM/background/battery checks remain separate |
| Medium | GPS summary: implemented, requested layout/split speed missing | `ActivitySummaryScreen.kt`: default diagnostics/charts, time/pace splits | Promote route, collapse details, retain ascent, add speed with valid counters and partial split labels |
| Medium | Geographic basemap: missing | `PrivateRouteMap.kt` uses neutral style and route canvas | Keep explicit offline route-only view; no implicit paid tiles or external route requests |
| High | Personal calorie model: missing | Existing CALORIES score/prescription is not expenditure | Versioned activity estimate, optional profile inputs, reference fallback warning, no double counting |
| Medium | Muscle groups: missing | `CatalogMovement` has no muscle metadata | Versioned stable-ID mapping, cited educational primary/secondary groups and unknown custom state |
| High | Web authentication/API: locally implemented, real integration unverified | `platform-20261023.md`: recorded 59 web tests, 54 routes; no fresh execution yet | Fresh local tests where available; do not equate route parity with SQL authorization proof |
| High | SQL/migration/GDPR: incomplete/unverified | Platform report lists missing metadata/import/bulk approval/export policy and missing real SQL environment | Keep blockers explicit; do not run old cloud scripts or install SQL implicitly |
| High | Android online integration: incomplete | `PublicClubs.kt` legacy hostname and `PasswordAccount.kt` memory-only legacy account flow | Report old/new API mismatch; no unverified endpoint cutover in this UI upgrade |
| High | Release/security/cloud readiness: unverified | Platform phase gates, cold app-key cache, 48-hour/SQL/device gaps | No deployment, final security approval, cost or physical-device claims |
| High | Broader Compose screenshot/instrumentation: historical failures, not reproduced yet | Share/GPS QA records SnapshotStateObserver/native-focus failures | Run focused device tests and retain failure evidence; do not disable tests to create success |

## Test plan (before implementation)

1. Domain: exact 1-km/partial speed examples, zero/missing/invalid duration,
   gaps, pauses and legacy counters; active/gross kcal, reference weight,
   missing inputs, RMR formula, historical age/profile snapshots and overloads.
2. Catalogue: every canonical movement ID and added outdoor ID resolves to
   a reviewed mapping or explicit unknown; no translated-name lookup or seed edits.
3. Persistence: backward-compatible profile/result decoding; additive Room
   migration with old sessions, routes and snapshots preserved across reopen.
4. UI: optional local fields remain optional; estimate info dialog names
   assumptions and uncertainty, local-account action; compact summary retains
   route, ascent and splits, diagnostics hidden by default.
5. Device: targeted profile/summary/library flows, EN/ES, light/dark,
   readable screenshots, missing-data/legacy state; no synthetic scored result.
6. Existing build/lint/style checks and focused JVM, Room and device tests.
   Record exact commands/results, distinguishing fresh from UP-TO-DATE.

## Intended semantics

MET active energy is separate from resting daily expenditure and machine scores.
Optional sex-for-equation is not Rx prescription. Missing bodyweight may use
an explicitly labelled 70-kg reference, never a fabricated profile field.
Incomplete demographics do not block an activity estimate; missing actual
duration or unsupported activity remains unavailable. Existing source/privacy
and score facts are unchanged by visual simplification.

The owner's additional request supersedes the attachment's original
missing-profile rule: attempt an estimate with disclosed assumptions, including
reference weight when absent. Actual activity and duration are still required.
Age/height/sex support a separate adult resting-energy estimate; they do not
justify inventing a calibrated exercise model. Lifted weights remain
per-exercise result facts, not an ambiguous extra account bodyweight field.
Use optional resistance-training intensity as the account default instead.

Implementation and fresh verification outcomes follow.

## Fresh checks completed during implementation

- Web server/client TypeScript passed; web suites executed 29 server, 23 client
  and 7 tooling tests, all passing with zero skips. These are not SQL tests.
- Generated API inventory checked all 54 operations against the target list;
  Redocly lint passed; production dependency audit reported zero known advisories.
- Focused `GpsSplitsTest` executed after the speed changes and passed.
  GPS summary/navigation Kotlin compiled with the local cached toolchain.
- API35 emulator booted at 1080x2340 in read-only/no-snapshot mode. Wi-Fi and
  mobile data were disabled for the device checks. No physical device
  or Azure resource is used by these checks.

## Implemented outcome

- Optional device-local age with reference date, metabolic sex, height,
  bodyweight and resistance intensity; Rx remains independent. Profile and
  result decoding remain backward-compatible.
- Versioned, frozen session estimates and profile snapshots, active/gross energy
  distinguished from separate adult resting metabolism. Missing demographics
  still allow disclosed estimates; missing weight uses a labelled 70-kg example.
  The accessible warning/info action explains assumptions and uncertainty and
  opens the optional local account. Lifted load is context, not a kcal formula.
- All five persisted GPS sport IDs have explicit sourced reference activities.
  Device testing exposed missing free-run/trail-run/hike mappings; these were
  corrected and a catalogue-ID equality regression test added. Custom unsupported
  activities still show an explicit unavailable state.
- Primary/secondary educational muscle sidecar covers every canonical/local key
  with a reviewed mapping, explicit unknown, or rest/not-applicable state.
  Library prescriptions and builder rows use the same EN/ES component.
  Unknown is not an invented full-body mapping; many complex variants remain
  deliberately unknown. The optional overview does not claim equal activation.
- Summary metrics now use a responsive grid: four or fewer metrics use two
  columns (four metrics form 2x2); larger sets use three columns, or four when
  the grid has at least 600 dp of available width. Long EN/ES labels wrap without
  truncation. This applies to the four headline metrics and expanded diagnostics.
- The private route follows the headline grid, ahead of the energy card;
  no elevation line chart is displayed. Existing numerical ascent remains.
  Diagnostics/pace chart are collapsed by default. The route is offline geometry,
  explicitly not a geographic basemap, with visible segment start/end markers.
- Kilometre splits show moving time and average moving speed, including the
  final partial split and sub-metre remainder. The optional mph display does not
  change 1-km boundaries, stored facts, bodyweight units or calculation inputs.

## Final local verification

| Check | Observed result |
| --- | --- |
| Domain JVM suite | 79 passed, zero failures/skips; includes energy, all GPS IDs, eight muscle tests, and exact 12/10/10-km/h split examples |
| GPS / sharing / workouts JVM suites | 7 / 23 / 32 passed, zero failures/skips |
| API35 app instrumentation | All six summary/library tests passed offline, including optional profile save/recreation, persistent legacy reference warning, EN/ES muscle metadata, collapsed overview, original Fran prescription, speed unit change, raw point preservation and private snapshot pixel equality |
| Responsive grid instrumentation | Additional focused rerun passed: actual 2x2 headline positions, three-column expanded phone metrics, and four-column expanded landscape metrics |
| Room instrumentation | Three tests passed: additive 8-to-9 energy migration, every exported released version to current, and original pre-Room version 1 |
| Debug / test APKs | Built successfully; debug app and tests installed and executed on isolated API35 emulator |
| Optimized release | `:app:assembleRelease` passed with R8; unsigned APK generated, not signed/deployed |
| Android lint / static analysis | `:app:lintDebug` and `:app:detekt` passed; existing warnings remain |
| Kotlin style | Core model/domain/database and GPS checks passed. Full workouts check remains blocked by existing violations in ClubsScreen, ClubsViewModel, HomeScreen, OnlineAccountScreen, PasswordAccount and PublicClubs, plus older account/club tests; no violations remain in this upgrade's workout files |
| Canonical seed | `git diff --exit-code -- assets/opentraining_workout_library.json` passed; canonical asset unchanged |
| Screenshots | Twelve actual summary/route/split captures produced across EN/ES and light/dark; representative grid, route and split captures inspected locally |

Commands used the existing Gradle wrapper, JDK17 and cached Android SDK/dependencies
with `--offline --console=plain`; no new dependency or tooling was installed.
Instrumentation used `adb -s emulator-5570 shell am instrument -w -r` with
`ActivitySummaryUiTest`, `WorkoutLibraryUiTest`, `EnergyMigrationTest` and
`ReleasedMigrationPathsTest` class selectors. The profile/reference test initially
failed on the missing canonical sport mapping; its final rerun passed after the
root cause was fixed, rather than removing the reference assertion.

## Remaining acceptance boundaries

The online-platform issues in the pre-upgrade matrix are still open: real SQL
authorization/integration, Android legacy transport cutover and secure online
session lifecycle, unattended app-key readiness, outstanding GDPR/library/bulk
features, cloud deployment and 48-hour cost/availability acceptance.

Physical GPS accuracy, OEM background recording/battery behavior, Android's full
device/API matrix, calibrated physiological accuracy and professional muscle
activation review are not established by emulator/unit tests. No cloud resources,
external account data, paid map tiles, commit or deployment were created.
No assertion here treats the whole dirty worktree as release-approved.

Implementation references:
[energy decision](../adr/0020-local-energy-estimates.md),
[energy handoff](../handoffs/workout-insights-energy.md),
[movement decisions and source provenance](../handoffs/workout-insights-movements.md).

## Follow-up: workout schemes, compact calories and GPS maps

Implementation plan:

1. Trace workout creation, persistence, prescriptions and result logging together;
   support descending schemes such as 21-15-9, increasing ladders, and repeated
   movement positions in for-time/chipper workouts without deduplicating them.
2. Show only approximate active kcal and the accessible information icon in
   summaries. Keep the explanation short; detailed method/limitations belong in
   Settings > Local account. Preserve unavailable, reference and linked-GPS states.
3. Restore geographic route-map context in activity summaries and share outputs,
   using bounded consented online map access with an offline fallback and frozen
   local imagery for sharing. No raw route upload is introduced.
4. Validate exact creation-to-logging semantics, repeated movement ordering,
   calorie layout/navigation/localization and summary-to-share map behavior with
   focused unit and API35 tests. Physical GPS accuracy remains a separate boundary.

Calorie display intentionally shows only active energy, not gross expenditure
or daily resting metabolism. Reference estimates disclose the 70 kg assumption
in the short information dialog, which links to Local account. Editing optional
profile details does not rewrite old result snapshots.

Initial follow-up verification:

- Workout producer: 84 domain and 75 workout JVM tests passed. API35
  `WorkoutSchemesUiTest` passed 3/3 for descending scheme, finite increasing
  ladder, and repeated chipper rows through creation, saving and logging.
  Existing result content remained unchanged. Schemes list their rounds
  explicitly (for example 3-6-9-12); an unbounded ladder is not inferred.
- Web typecheck/build and 38 server, 26 client, 13 tooling tests passed,
  including canonical schema-copy equality. No cloud deployment is part of
  this feature task.
- Existing unrelated workout-module formatting debt remains outside the
  changed builder/logging files. New calorie account-screen line-length
  violations were corrected, not waived.
- GPS implementation and integrated calorie/map device acceptance still need
  final compilation/execution; source edits alone are not acceptance evidence.

### Final integrated follow-up results

The following supersedes the initial pending checks above:

- Android JUnit XML: domain 85, workouts 46, GPS 7 and share 30 tests,
  zero failures/errors/skips (168 total). Counts are from final result files,
  not accumulated across repeated or filtered producer runs.
- Integrated debug/test assembly and app lint passed.
- API35 combined `EnergyEstimateUiTest`, `ActivitySummaryUiTest` and
  `WorkoutSchemesUiTest`: 10/10 passed. Covers compact kcal/status explanations
  in EN/ES, detailed account help/navigation, unchanged historical reference,
  summary grid/route, and create/save/log schemes and repeated chipper rows.
  An initial test-only substring assertion was corrected and the full selector
  rerun; no production behavior was bypassed to obtain the pass.
- API35 `RouteBasemapRendererTest` plus opt-in `RouteBasemapLiveOsmTest`:
  6/6 passed with real OSM access after restoring emulator Wi-Fi. Earlier
  network-unreachable evidence is superseded. Covers live tile capture,
  default-off consent, frozen/cache reuse, no-network share rendering, explicit
  provider/offline errors, attribution and opt-out cache deletion.
- Web server 40/client 28 tests passed; final production build/typecheck and
  tooling 13/13 passed. Backend validator tests: 74 passed, 16 prerequisite
  skips, zero failures. Canonical fixtures and generated schema copies validate.
- GPS/domain/model ktlint passed. Workout/share module-wide ktlint still fails
  on unrelated pre-existing Club/account files; latest report contains zero
  violations in this task's touched production files. This is not a claim that
  the full repository formatting gate passes.

Maps are opt-in in the activity summary. OpenStreetMap receives tile areas/IP,
not raw route uploads; cached/frozen imagery includes attribution. Without
consent, connectivity or retained tiles, an explicitly labelled route-only
fallback remains available. Viewed imagery is cached within bounded storage;
old snapshots can be evicted. Sharing draws saved tiles locally.

No commit, cloud deployment or newly signed production release was requested
or performed for this follow-up. Debug APKs are local build outputs. Physical
GPS accuracy, OEM lifecycle and the full Android/API/GPU matrix remain separate.

## Main branch reconciliation

All four GitHub branch heads were fetched and compared on 2026-10-23.
`copilot/migrate-app-to-android` and `copilot/offline-first-training-app`
were already ancestors of main. The remaining
`copilot/remove-unneeded-workflows` commit is merged with history preserved.
Its CI consolidation retains the newer Android checks/Room baseline/API matrix,
includes current web build/typecheck/tests, and keeps the protected production
release workflow separate. Duplicate standalone admin/backend/Android workflows
are removed without discarding their verification jobs.

The reconciliation includes the local workout-scheme, calorie and GPS-map
implementation/test changes documented above. Web build/typecheck/full suites,
Android targeted JVM/app lint/debug assembly and actionlint were rerun on main
and passed. Existing unrelated module-wide ktlint failures remain as documented;
no gates were removed or relaxed to hide them.
