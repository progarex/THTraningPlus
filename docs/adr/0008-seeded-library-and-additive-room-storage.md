# 0008: Seeded library and additive Room storage

## Context

The supplied Logging v2 JSON contains 135 workouts and 66 English/Spanish
movements. It includes source-owned string IDs, per-sex box heights and loads,
rep schemes, relative loads, and interval distance/completion scores not offered
by the custom-builder format matrix. Existing personal journal snapshots and
backups must remain intact.

## Decision

Keep the supplied JSON unchanged in `assets/opentraining_workout_library.json`.
Package only that JSON into the workout feature's APK assets via a Gradle Sync
task. Validate its version, identities and movement references with pure Kotlin
models before opening an import transaction.

Room schema 3 adds separate movement, workout and seed-marker tables; it does
not replace or reinterpret the legacy journal. An explicit 2-to-3 migration
preserves the snapshot table. Import every seed row and the marker in one
transaction on IO during first launch. A transaction-local marker check prevents
concurrent double imports; future app starts read Room, not a seeded in-memory
fallback. Errors are displayed with retry, never represented as an empty success.
Do not reapply seeds over rows subsequently owned by server updates.

Preserve the library's source IDs exactly. They are not newly client-generated
entity IDs. The declared score type is authoritative for imported content; the
builder matrix constrains only custom creation and must not reject valid
supplied interval DISTANCE or COMPLETION workouts.

Store accent-normalized bilingual search text in Room and use an in-memory index
loaded from those rows for this 135-workout library. Search is word-based and
matches all query words across name/description/movement names. Measure the
specified 500 ms threshold on device rather than claiming SQLite FTS or
large-library performance. Use keyed lazy lists, explicit category/score/tag
filters, per-sex Rx selection, locale-aware load display and the required HYROX
disclaimer. Do not invent unsupported equipment metadata.

## Alternatives

- Put seed rows into the existing JSON snapshot: rejected because legacy
  validation intentionally permits only its original read-only sample.
- Rewrite or replace old sessions: rejected because scores cannot be inferred
  safely from targets or incomplete movement actuals.
- Generate substitute workouts or silently repair source definitions: rejected;
  the user supplied the exact dataset.

## Remaining scope

This is the M1 library slice, not completed Logging v2. Profile/bodyweight
resolution, equipment metadata, the new builder, score-entry components,
timer/GPS prefills, typed session persistence and PR/history integration remain
explicit follow-up work. The legacy journal is retained alongside the library;
no claim is made that its generic actuals form satisfies Logging v2.
