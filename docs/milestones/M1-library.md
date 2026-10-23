# M1 library/domain slice - Logging v2

The subsequent [offline logging delivery](offline-logging.md) adds mandatory
local-profile onboarding, branded loading, typed manual scores, drafts and
result/PR history. Its status supersedes this report's former library-only
entry-point limitation. Full M1-M3 acceptance remains open.

## Current fresh-start revision

The user subsequently rejected legacy retention and explicitly authorized
deleting old workouts, sessions, records and drafts while retaining settings
and the new library. ADR 0009 supersedes the preservation statements below.
Room schema 4 now extracts settings and drops the old snapshot transactionally.
The old Android domain/repository/forms/timer/editor/history/backup code and its
obsolete tests are removed. The new entry point opens the library directly,
with independently persisted settings; no legacy logging is reachable.

Equipment mapping is a separate, unapplied review proposal covering all 66
source movements exactly once. No seed definitions were edited.
The new-only app currently offers browsing/prescriptions and settings only.
Replacement logging, timers, profile, builder, history, PRs and sharing remain
open; M1 and Logging v2 must not be declared complete.

Fresh-start revision verification:

- Debug and R8 release builds, Android lint and relevant ktlint checks passed.
- App detekt passed without a baseline. The baseline covering the removed old
  implementation was deleted, not regenerated.
- Four domain and five new preferences JVM tests passed, with no failures/skips.
- All eight database tests passed on API 26: upgrade from original SQLite,
  fresh install, empty journal, unsupported version, historical 2-to-3 path,
  3-to-4 reset/library preservation, malformed-settings rollback and corruption
  preservation.
- All eight remaining app tests passed on API 26: three branding, three seed/
  search and two new-entry-point UI tests. The latter cover Fran and persisted
  language across Activity recreation with no old Today/History/sample routes.
- The actual APK was installed and launched separately after instrumentation,
  and the new library/Fran screenshots were refreshed and visually checked.
- Proposal coverage checked against the real seed: exactly 66 movement keys,
  no missing/extra/duplicate keys. The seed SHA-256 remains unchanged.

API 35 verification of the fresh-start revision and hosted CI remain pending.
The verification in the historical slice below predates this revision; removed
legacy implementation tests are not included in the current passing counts.

## Plan and delivered scope

Modules: core model/domain/database, workout feature and Android app entry points.
Entities: localized movements, source-owned workout/block prescriptions, score
and format enums, library import metadata. Screens: category browsing,
name/movement search, score/tag filters and read-only prescriptions.

Preserve existing journal snapshots, sessions and backups. Import the supplied
135 workouts and 66 movements without recreating content, inferring results or
applying the custom-builder matrix to source-owned workout definitions.

The user explicitly deferred hosted CI after API 26 checks passed; see ADR 0007.
This document records a working slice, not completion of M1 or Logging v2.

## Implemented

- The exact supplied JSON is retained in `assets/opentraining_workout_library.json`
  and packaged in the APK. SHA-256:
  `F2A3DA48FFF14272C9BB7B0A1D1A7EBC71317E014718D0366FB0C5E7D6C431EC`.
- Pure-Kotlin serialized models preserve source IDs, localized movement names,
  per-sex loads/box heights, rep schemes and optional prescription fields.
- Room schema 3 adds separate library tables. An explicit tested 2-to-3
  migration preserves existing data. First launch validates and imports the
  entire library and marker in one transaction on IO; retries cannot duplicate
  rows or overwrite the personal journal.
- The app starts library initialization without requiring an account or opening
  the library screen. Subsequent launches read Room.
- A new Workout library entry is available from Home and the personal library.
  All seven categories, score-type and tag filters, bilingual accent-insensitive
  search and keyed lazy lists work offline.
- Prescriptions show original rep schemes, localized movement names, loads in
  kg/lb, explicit male/female Rx selection, relative-bodyweight expressions,
  interval/rest data and HYROX disclaimers. Library prescriptions are read-only.
- Existing personal logging/editor/history remain intact; the new score screen
  is not silently represented by the legacy generic actuals form.

## Verification

- Debug and R8-minified unsigned release builds passed.
- Android lint, unchanged app detekt baseline, new-module ktlint passed.
- Four new pure-Kotlin domain tests passed, exercising the real supplied JSON,
  catalog counts, source references, cap routing and Spanish search normalization.
- Existing 24 JVM regression tests passed.
- All 24 app instrumentation tests passed on API 26, including three seed import/
  search tests and a real Fran search/prescription UI test.
- All six database instrumentation tests passed on API 26, including the new
  Room 2-to-3 migration and the existing legacy/corruption-preservation cases.
- Search tests assert the actual 500 ms threshold for English, Spanish and
  benchmark queries, plus combined score/category/tag filters.
- Actual offline library and Fran prescription screenshots saved as session
  deliverables. These are not score-card screenshot tests.

Hosted CI and API 35 reruns for this slice remain pending. Prior API 35 checks
covered the M0/branding baseline, not this library change.

## TODO(scope) and milestone gate

- TODO(scope): The full M1 profile, weight-history/relative-load resolution and
  replacement format-first builder are not implemented by this slice.
- TODO(scope): The seed contains no equipment metadata. Equipment filtering
  needs an explicit supplied/approved mapping rather than inferred equipment.
- TODO(scope): Decide how legacy sessions with no unambiguous final block score
  are presented in the new model. Do not synthesize results from targets.
- TODO(scope): ScoreInput components, typed performed-session scores, Rx/Scaled/
  Rx+ overrides, RPE/date/notes, load recall and details remain the logging slice.
- TODO(scope): Timer/round-counter and GPS prefills depend on their actual
  engines; no fake prefills were added.
- TODO(scope): New per-block PR/RM/history/chart logic and share-card score
  integration remain the following slice. The confirmed DISTANCE_TIME and
  LOAD_SETS comparison rules are recorded in ADR 0007.
- TODO(scope): The score-input screenshot matrix and scoring/PR branch-coverage
  acceptance remain unverified until those components exist.

M1 and the complete Logging v2 acceptance gate remain open. Do not declare the
new logging UX, PR engine, GPS or all-format builder finished from these results.
