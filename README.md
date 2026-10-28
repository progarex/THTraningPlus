# OpenTraining+ — offline-first training journal

## Online clubs platform

The current target is the [single-origin application](apps/web/README.md):
one Node 24/Fastify API and React SPA, username/password authentication,
one Linux deployment ZIP, App Service F1 and Azure SQL free offer.
See [ADR 0019](docs/adr/0019-web-sessions-and-android-app-keys.md),
[phase gates](docs/milestones/singleapp-phase-gates.md) and the
[integration contract](docs/migration/singleapp-contract.md).
The latest target separates SQL-backed web cookie sessions under
`/api/web/v1` from Android app-key/JWT requests under `/api/app/v1`.
The [current verification report](docs/qa/platform-20261023.md) records the
deployed web/SQL app, native Android cutover, real-SQL and live-device acceptance,
and remaining independent release gates. Historical local-only statements below
are not the current deployment status. Personal workouts/results remain local;
no implicit upload is introduced.

Deployment automation uses the protected, manually dispatched
[GitHub Actions connected release](.github/workflows/release.yml): verify web/SQL,
deploy web, derive its URL, build/sign Android with a generated key, register that
exact key and require backend acceptance before publishing artifacts.
See [production environment/OIDC/signing setup](apps/web/README.md#connected-android-releases).
Only existing resources in `rg-opentrainingplus` are targeted by default.

Pull requests and pushes use the consolidated
[Build app workflow](.github/workflows/build-app.yml), covering the current web
app, native Android checks/device matrix and retained legacy admin/backend
checks. Production deployment remains a separate manual workflow.

[Code migration map](docs/migration/code-map.md),
[data verification status](docs/migration/data-verification.md),
[cost model](docs/finops/singleapp-cost-model.md) and
[human-only actions](docs/handoffs/outside-scope-actions.md) describe the current
scope. Earlier Azure/Flutter/Supabase architecture below is historical.

## Native Android specification update

The newly supplied Android build specification is authoritative, as confirmed
by the user. The subsequent fresh-start decision explicitly replaces legacy
Android workflows and deletes legacy training data, retaining settings and the
new seeded library. See [the reset decision](docs/adr/0009-new-only-training-data.md).
The app is now **OpenTraining+**, using the original logos,
Android icons, Archivo/Inter fonts and orange/ink palette supplied in
[assets](assets/). See [the branding decision](docs/adr/0006-opentraining-brand-assets.md).
The historical architecture and delivery notes below describe the legacy
implementation, not the target architecture. In particular, Supabase and manual
conflict selection are superseded for the new Android online layer; no backend
replacement or data upload is implemented by M0.

See [architecture decisions](docs/adr/) and the
[M0 milestone status](docs/milestones/M0.md) for scope, verification and blockers.
The original generated 60-workout/66-movement library is bundled and imported into
Room offline; see the [M1 library slice](docs/milestones/M1-library.md).
This is not yet completion of the Logging v2 score-entry and PR requirements.
The current Android app requires a local profile before entering the main UI.
It includes a Home dashboard, instantly filtered seeded/custom library, multi-block
workout creation, per-block logging, durable drafts, offline result history/PRs
and profile/preferences editing in Settings. Category chips now show results
without requiring search text, superseding the earlier search-only behavior.
Home offers a last-session card and SQL-aggregated weekly statistics; Results
has list/calendar views with reusable offline result sharing.
Home also offers Free run, Hike, Bike,
Walk and Trail run with optional foreground GPS recording, including while the
screen is locked. GPS-capable definitions show a location icon.
See [offline logging delivery](docs/milestones/offline-logging.md) for score
rules, persistence and remaining scope. Old logging, timers, builders, history
and backup workflows have been removed. The new builder and GPS recorder are
described in [Home and GPS tracking](docs/milestones/home-gps.md); interval
timers and export replacements are not yet delivered. Equipment mapping is
[proposed for review](docs/data/equipment-mapping.proposed.json), not applied.
See [the dashboard sprint report](docs/milestones/offline-dashboard-sprint.md)
for delivery scope, QA evidence and outstanding acceptance gates.
The remaining delivery notes below are historical and do not describe the
current new-only Android feature surface.

Independent personal training software. No affiliation with third-party sport
organizations is implied. Do not import third-party content without permission.

## Delivery status and blockers

This repository started with only a README. It did not contain an existing
application, maintenance SQL, authorized movement/workout seeds, or branding.
The OpenTraining+ brand pack has since been supplied and integrated into Android.
The requested **100 movements and 141 workouts are not available**. Any included
original examples are development samples, not a substitute for that library.
No Supabase project credentials or deployment have been supplied.

The implementation is being delivered in vertical slices. Features and
verification results below describe actual implementation, not a claim that
the entire product acceptance specification has been met.

## Technical decisions

- The Android journal is native **Kotlin and Jetpack Compose**, using Material 3,
  lifecycle-aware ViewModel/StateFlow, coroutines, and private SQLite storage.
  It does not embed Flutter or require a Dart runtime.
- The separate community administration website remains Flutter Web. Its Dart
  domain package and the legacy mobile sources are retained for compatibility
  reference; Android builds and workflows do not depend on them.
- Personal actions commit locally first. Membership and authentication must
  never gate library, execution, history, or local export.
- Immutable workout versions and frozen session prescriptions protect historical
  results from later library, community, preference, or record updates.
- Canonical integral quantities distinguish missing values from zero. Conversions
  and plate rounding belong in the domain package, not widgets.
- Supabase PostgreSQL supplies online authorization and transactional revision
  checks. Its SDK is a transport, **not an offline synchronization engine**.
- No telemetry, leaderboards, messaging, booking, payments, or implicit coach
  access to athlete history.

### Repository and data boundaries

The local Health Connect and Catalan/Italian workstream is documented in
[Health Connect and four-language support](docs/milestones/health-connect-localization.md),
including its on-device data boundary, migration requirements and external
release gates. Health Connect data remains excluded from data exports and AI
prompts. Users can explicitly review, save and share summary images or videos
with available metrics and source attribution; nothing is sent automatically.

| Location | Responsibility |
| --- | --- |
| `apps/android` | Kotlin/Compose Android journal, SQLite repository, native file adapters |
| `apps/mobile` | Legacy Flutter reference for backup migration; not the Android build |
| `apps/admin` | Authenticated community administration; no athlete-private-log views |
| `packages/training_domain` | Dart contract/rules for web admin and migration reference |
| `backend/migrations` | Server entities, RLS, mutation/publication RPCs, audit history |
| `backend/tests` | Reproducible database authorization and integrity checks |

The model separates movements, workout definitions/versions, ordered sections,
movement prescriptions, athlete preferences, active sessions, results/actual
sets, communities, scoped memberships, publications, and synchronization state.
Bundled samples, downloaded content, personal adaptations, and public snapshots
must retain distinct ownership/source identities. An adaptation is a new
personal definition with attribution, never an edit to its source.

### Offline/sync and conflict policy

1. A successful local edit and any opted-in outbox mutation must commit in the
   same local transaction. IDs are client-generated; no network round trip is
   required to create personal content.
2. Personal backup/sync is opt-in. Joining a community does not opt an athlete
   in. Anonymous/local data is not automatically attached to a newly signed-in
   account.
3. Online mutations carry an idempotency key, entity ID, expected server
   revision, and payload or deletion tombstone. Serialize each entity's
   mutations; repeat the same key after ambiguous network failure.
4. The server checks identity, authorization, and expected revision in a
   transaction. A server-ordered change sequence—not client time—drives pulls.
   Persist pulled changes and their cursor atomically on the client.
5. A stale revision is a conflict, including edit/delete races. Preserve the
   local candidate and server version; require explicit selection or duplication.
   Never silently use last-write-wins for personal results.
6. Retry transient failures with capped exponential backoff and jitter.
   Authentication, authorization, and validation failures require visible,
   actionable states rather than endless retries.
7. Revocation stops future community fetch/management access. Previously
   downloaded prescriptions and an athlete's results remain locally available;
   cached content is not evidence of current membership. Active sessions never
   change with a publication update.
8. Signing out or token expiration must not delete or disable local training.
   Isolate each online account's credentials, cursors, and pending private
   mutations; never replay one account's queue under another identity.

These are protocol invariants. Server primitives alone do not constitute a
finished mobile sync engine; deployment and end-to-end checks are required.

### Timer interruption policy

Timers use persisted timing anchors, accumulated active duration, and explicit
running/paused state, not the number of UI callbacks. A cold restart, backward
clock movement, or ambiguous wall-clock change requires an explicit recovery
decision. A forward wall-clock jump cannot be distinguished reliably from
elapsed time without a trusted platform clock; do not silently accept it after
restart. Paused time must not accrue. Persist recovery decisions.

UI callbacks and audio/haptic cues are not reliable while an application is
suspended. Background alarms, lock-screen controls, Android foreground-service
behavior require platform-specific implementation and device verification.
The native Android journal does not promise background alerts or lock-screen
controls. Do not depend on them for correctness.

## Phased implementation and parity checklist

The final status of each feature is recorded after implementation and validation.

1. Offline domain, original seed samples, SQLite storage, library/builder,
   execution, actual-result entry, frozen snapshots.
2. History, locally recalculated records, preferences, transactional backup and
   restore, local images.
3. Authentication, community authorization, web administration, immutable
   publications, downloaded content and durable synchronization.
4. Opt-in personal cross-device sync, conflict UI, explicit public snapshots.
5. Authorized complete seed migration, accessibility/localization audit,
   Android release/device tests.

| Required feature family | Delivery tracking |
| --- | --- |
| Offline dashboard, library, personal workouts and structured builder | Mobile source implemented; runtime verification pending; advanced prescription fields incomplete |
| Execution, recovery, autosaved actual-result drafts | Mobile/domain source implemented; device lifecycle checks pending |
| Preferences, units, classifications, history and records | Shared rules tested; basic mobile preferences/history; automatic record/classification UI and full filters outstanding |
| Full-fidelity backup, CSV and local sharing | Validated JSON backup and basic PNG sources; CSV and complete sharing editor outstanding; device verification pending |
| English/Spanish, themes, accessibility | Basic localization/themes; complete translation and accessibility audit outstanding |
| Communities, scoped roles, web administration and publication | Server/admin slices implemented, including revision-bound draft/publication; no mobile community download/feed integration |
| Durable outbox, incremental pulls, conflicts and account isolation | Server revision/pull primitives; durable mobile sync engine and conflict UI outstanding |
| Optional personal cloud sync and revocable public links | Server primitives only; no mobile opt-in sync/publication UI |
| Complete authorized 100/141 seed library | Blocked: source/permission absent |
| OpenTraining+ Android branding | Supplied assets integrated; see ADR 0006 |
| Android release readiness | Native Gradle project and CI/device-test workflows provided; successful APK/device verification and release signing still required |

Outstanding production work also includes percentage/RPE and variant-specific
load resolution, rep ladders/supersets/tempo, per-section scoring aggregation,
the full per-set/section/interval logging UX, all requested history
filters/progress charts, the complete image layout families and photo editor,
validated logo ingestion, full gym location/timezone metadata, community
movement/official-library administration, cloud-account deletion, and release
signing. Do not treat
server primitives or an editor's generic JSON field as a complete implementation
of those user-facing features.

## Native Android migration

The primary personal-training application is now `apps/android`, with a checked-in
Gradle wrapper, Kotlin sources, Compose screens, and Android manifest. The
existing Supabase schema and the separate web administration application are
unchanged; this migration does not add cloud synchronization.

The Android journal uses Room baseline 10. All pre-baseline data is disposable:
older databases and downgrade databases are destructively recreated, including
settings, user-created training data and the bundled-library import marker.
The new original seed is imported once into the fresh database; no legacy JSON
journal or historical Room migration chain is retained. Only the exported
`10.json` schema is maintained. See [seed provenance and regeneration](assets/README.md#original-workout-library).

The legacy Flutter implementation remains in `apps/mobile` as a migration and
behavior reference, not a second Android entry point. No iOS delivery is claimed.
The outstanding product requirements in the parity checklist above remain
outstanding unless explicitly implemented in the native screens.

Native screens cover the dashboard, searchable workout/movement libraries,
personal workout editing with saved drafts, frozen session prescriptions,
actual-result entry/editing, section timers, history, and English/Spanish
preferences. Android's document picker handles backup transfer; result sharing
supports text and locally rendered 1080-wide PNG cards in three aspect ratios.

### Migration verification

- Gradle scaffolding and the pinned 8.11.1 wrapper were generated with Gradle's
  standard `init` and `wrapper` tasks.
- Local `assembleDebug`, `testDebugUnitTest`, and `lintDebug` were attempted.
  Dependency resolution stopped at Android Gradle Plugin 8.9.2 because Google's
  Maven endpoint was inaccessible in this sandbox. This is **not** a successful
  Android compilation, Gradle test run, lint result, or APK build.
- Separately, the installed Kotlin 2.4.21 JVM compiler compiled the domain and
  SQLite repository against Android SDK 35/coroutines 1.10.2; **24 domain JUnit
  tests passed** using the declared JSON/JUnit dependencies. This narrower check
  does not verify the pinned Kotlin 2.1.20 Android/Compose toolchain.
- GitHub Actions runs Android lint/JVM tests/APK assembly and instrumented Compose
  tests on API 26 and 35, independently from the PostgreSQL authorization tests
  and the Flutter web administration checks. These workflows still need a
  successful run; configured checks are not executed checks.
- The existing PostgreSQL 16 SQL authorization/integrity and concurrency suites
  passed locally after updating the project commands and workflows.
- Release signing, physical-device lifecycle/reboot checks, native sharing,
  accessibility, and complete backup parity still require device verification.
- Automated validation reported zero GitHub Actions CodeQL alerts, but did not
  report Kotlin analysis. The automated code-review service's configured model
  was unavailable. Neither result certifies the Android implementation.

## Historical verification record (before Kotlin migration)

- Shared package: dependencies resolved with the official standalone Dart
  **3.13.6** SDK; formatting completed; `dart analyze --fatal-infos` reported no
  issues; **22 unit tests passed**.
- PostgreSQL **16**: backend SQL regression assertions and concurrent mutation /
  last-owner race checks passed, including READ COMMITTED and REPEATABLE READ
  scenarios. Draft/publication conflict regressions passed. These checks use
  local Supabase auth/storage stubs.
- Administration: standalone configuration/publication checks passed, including
  revision-bearing publication requests. These are not Flutter widget or
  browser tests.
- Setup: Makefile help/platform-generation dry run and diff whitespace checks
  passed. These do not constitute platform generation or a build.
- **Not verified:** Flutter widget tests, Flutter Web runtime, Android build or
  integration tests, a fresh airplane-mode installation, process/reboot recovery
  on devices, native share-sheet behavior, PNG dimensions from a running Flutter
  engine, real Supabase deployment/storage/authentication, and two-device mobile
  synchronization.

Automated review was invoked but its configured model was unavailable in the
review service. CodeQL performed no analysis because it found no supported
language changes for this Dart/SQL implementation. These are **not clean scan
results**. A separate read-only review found a stale-publication race; its
revision-bound fix was independently confirmed. Mobile timer recovery now checks
wall-clock changes against monotonic time before mutations, pauses on
discontinuities, and offers a last-saved-time or monotonic-estimate choice.
Regression coverage includes pause and result-logging paths; Flutter tests were
not executable in this environment. Secret scans passed before implementation
commits. Do not interpret these checks as proof of full feature parity or
security certification.

## Setup and reproducible checks

### Toolchain

Android requires **JDK 17**, Android SDK platform **35**, and SDK build tools.
Set `ANDROID_HOME` or an untracked `apps/android/local.properties` with `sdk.dir`.
The wrapper pins Gradle **8.11.1**, Android Gradle Plugin **8.9.2**, Kotlin
**2.1.20**, and Compose BOM **2025.04.01**. Android supports API **26+**.
Google Maven, Maven Central, and the Gradle distribution must be reachable.
Open `apps/android` directly in Android Studio; do not generate Flutter runners
for the Android application.

Only the separate web admin and Dart contract tests need **Flutter 3.47.7 stable /
Dart 3.13.5**, with package SDK constraints Dart 3.12+ / Flutter 3.44+.

### Resolve dependencies and verify Android

From the repository root:

```sh
make dependencies
make verify
make android
make android-test # attached API 26+ emulator/device required
```

On Windows, use PowerShell and the checked-in Gradle wrapper instead of Make:

```powershell
.\apps\android\gradlew.bat -p apps\android :app:assembleDebug
.\apps\android\gradlew.bat -p apps\android :app:lintDebug :app:testDebugUnitTest
```

Set `JAVA_HOME` to your JDK installation and `ANDROID_HOME` to your Android SDK
directory before running these commands. In Android Studio's SDK Manager, install
Android SDK Platform 35 and Android SDK Build-Tools 35.0.0. The first build
downloads Gradle and project dependencies. In VS Code, **Terminal > Run Build
Task > Build Android debug APK** runs the same debug build.

The debug APK is written to `apps/android/app/build/outputs/apk/debug/`.
It is not a signed production release. Do not check signing keys, local SDK
paths, or build artifacts into git.

Run the journal on an attached device:

```sh
cd apps/android
./gradlew :app:installDebug
```

No account, internet permission, or backend environment variables are needed for
personal training. For web administration, run `make platforms admin-dependencies
admin-verify`, create a Supabase project, apply the SQL
migrations in order, configure authentication redirect URLs, then provide public
client configuration:

```sh
export SUPABASE_URL='https://YOUR_PROJECT.supabase.co'
export SUPABASE_ANON_KEY='YOUR_PUBLIC_CLIENT_KEY'
make admin
```

The example values above are not credentials. Never put a service-role key into
Flutter, a web build, exported data, or version control. A web client is publicly
inspectable: authorization must be enforced by PostgreSQL/RLS, not by hiding
controls.

### Data and privacy

Local JSON backups and CSV exports can contain private training information.
Treat exported files as personal data; they are not encrypted cloud backups.
Only export/share them intentionally and store them somewhere appropriate.
Image export is separate from public-link publication.

The native journal does not currently implement account-based synchronization.
Signing into the separate web administrator therefore does not upload native
training history. A deployed server's opt-in sync RPCs are not evidence that the
mobile application is syncing.

Direct client logo uploads are deliberately disabled until a trusted ingestion
service can verify file signatures, size and decoded dimensions, re-encode
images, strip metadata, and mark validated storage objects. A user-supplied MIME
type or file extension alone is insufficient. Do not bypass this by making the
asset bucket public or granting arbitrary upload permissions.

### Required device acceptance run

After the automated checks pass on a machine with the SDK:

1. Fresh-install the Android build; enable airplane mode before first launch.
2. Browse the original examples; create a movement and multi-section personal
   workout; duplicate a sample without modifying its source.
3. Start, pause, resume and force-stop during a session. Relaunch and exercise
   the documented recovery decision; test backward/forward clock changes.
4. Log actual work, failed attempts and an unfinished result; verify prefills
   alone do not become completed work.
5. Edit/delete results and inspect recalculated records. Change a workout and
   preferences; verify previous prescriptions remain unchanged.
6. Export/restore a backup. Preview duplicates and reject malformed imports;
   verify a failed import changes no data. Inspect CSV independently.
7. Export every available image size; inspect PNG pixel dimensions and long
   content. Confirm no network upload or public link is triggered.
8. Switch English/Spanish and dark/light modes; audit large text, screen readers,
   contrast, numeric input and touch targets on an actual device.
9. With two authorized accounts/communities, verify role boundaries and that no
   coach or administrator can query private athlete records.
10. When client sync is implemented, interrupt pushes/pulls, replay idempotency
    keys, test edit/edit and edit/delete conflicts, revoke membership, expire
    tokens, sign out and switch accounts without losing local training.

These are release gates, not a report that these scenarios have already passed.

### Backend test isolation

The backend SQL test harness creates minimal `auth` and `storage` schemas and
roles in a **new, disposable local PostgreSQL database**. It is not a Supabase
replacement. Never run the bootstrap or assertions against a production
project or a database containing real user data.

```sh
createdb training_plus_test
psql -X -v ON_ERROR_STOP=1 -d training_plus_test -f backend/tests/run.sql
PGDATABASE=training_plus_test bash backend/tests/concurrency.sh
dropdb training_plus_test
```

For production, apply only the ordered files in `backend/migrations`, as the
database owner, to a fresh Supabase project. Review the migration before
application; take a backup before any later schema update. Configure auth,
email delivery, storage serving, and HTTPS separately. Bootstrap the first
platform administrator only through trusted database administration; never
expose service-role credentials to either app.

For example, after configuring `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER` and a
secure PostgreSQL password source for the migration-owner connection:

```sh
psql -X -v ON_ERROR_STOP=1 -f backend/migrations/001_initial.sql
```

The first administrator must already have an authenticated user ID; a trusted
operator inserts that ID into `public.platform_admins`. Do not grant ordinary
application users write access to that table. The public web key and the
migration-owner database credentials are entirely different credentials.
