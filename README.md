# Training+ — offline-first training journal

Independent personal training software. No affiliation with Terra Hybrid,
CrossFit, or HYROX is implied. Do not import third-party content or branding
without permission.

## Delivery status and blockers

This repository started with only a README. It did not contain an existing
application, maintenance SQL, authorized movement/workout seeds, or branding.
The requested **100 movements and 141 workouts are not available**. Any included
original examples are development samples, not a substitute for that library.
No Supabase project credentials or deployment have been supplied.

The implementation is being delivered in vertical slices. Features and
verification results below describe actual implementation, not a claim that
the entire product acceptance specification has been met.

## Technical decisions

- Feature-oriented Flutter mobile and web applications, with shared pure Dart
  domain models, validation, unit conversion, records, and timer recovery.
- Riverpod for dependency injection/state, GoRouter for navigation, and Drift
  over SQLite for native local persistence. Platform runners are generated with
  `flutter create`, not maintained as hand-written substitutes.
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

| Location | Responsibility |
| --- | --- |
| `apps/mobile` | Native personal journal, local SQLite repository, platform adapters |
| `apps/admin` | Authenticated community administration; no athlete-private-log views |
| `packages/training_domain` | Serializable snapshots, rules, calculations, fixtures |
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

Dart callbacks and audio/haptic cues are not reliable while an application is
suspended. Background alarms, lock-screen controls, Android foreground-service
behavior, and iOS notification permission/scheduling require platform-specific
implementation and device verification. Do not depend on them for correctness.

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
   Android release/device tests, iOS portability checks.

| Required feature family | Delivery tracking |
| --- | --- |
| Offline dashboard, library, personal workouts and structured builder | Pending verification |
| Execution, recovery, autosaved actual-result drafts | Pending verification |
| Preferences, units, classifications, history and records | Pending verification |
| Full-fidelity backup, CSV and local sharing | Pending verification |
| English/Spanish, themes, accessibility | Pending verification |
| Communities, scoped roles, web administration and publication | Pending verification |
| Durable outbox, incremental pulls, conflicts and account isolation | Pending verification |
| Optional personal cloud sync and revocable public links | Pending verification |
| Complete authorized 100/141 seed library and branding | Blocked: source/permission absent |
| Android release and iOS device readiness | Pending SDK/device verification |

## Setup and reproducible checks

### Toolchain

Use **Flutter 3.47.7 stable / Dart 3.13.5**, Java 17, and the Android SDK.
Version research used the official Flutter stable changelog and pub.dev package
metadata on 2026-10-20. Declared SDK constraints are compatible; this is not a
claim that dependency resolution or a native build has succeeded.

The newest Riverpod and GoRouter require Dart 3.12 / Flutter 3.44. The apps
instead pin older, API-compatible releases in their individual pubspecs; there
is no shared Pub workspace resolution. The mobile Drift 2.30 / sqlite3 2.x
stack still requires `sqlite3_flutter_libs`. Do not remove it using the
different migration guidance for Drift 2.35 / sqlite3 3.x native build hooks.
Native sharing/picking plugins may require newer Android Gradle/Kotlin tooling
and iOS deployment targets; check resolved requirements when generating runners.

Install Flutter from its official distribution. In this development sandbox
the Flutter SDK distribution endpoint returned HTTP 403, and neither Flutter
nor Dart was preinstalled. A standalone Dart 3.13.6 SDK was subsequently
available from the official Dart archive for domain checks. It does not supply
Flutter, its engine, or platform scaffolding. Do not confuse checked-in test
cases with executed tests.

### Generate platforms and resolve dependencies

From the repository root:

```sh
make platforms
make dependencies
make verify
make android
```

`make platforms` invokes the standard Flutter scaffolder without `--overwrite`;
application sources already in the repository must be preserved. Review the
generated Android/iOS/web platform files, native plugin minimum versions, bundle
identifiers, permissions, icons, and release signing before committing them.
Do not check signing keys, local SDK paths, or build artifacts into git.

The debug APK is not a signed production release. A macOS/Xcode environment is
required for iOS build and device validation.

Run the journal on an attached device:

```sh
cd apps/mobile
flutter run
```

No account or backend environment variables should be needed for personal
training. For the administration app, create a Supabase project, apply the SQL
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
dropdb training_plus_test
```

For production, apply only the ordered files in `backend/migrations`, as the
database owner, to a fresh Supabase project. Review the migration before
application; take a backup before any later schema update. Configure auth,
email delivery, storage serving, and HTTPS separately. Bootstrap the first
platform administrator only through trusted database administration; never
expose service-role credentials to either app.
