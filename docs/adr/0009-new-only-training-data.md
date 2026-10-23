# ADR 0009: New-only Android training data

Status: Accepted by the user for legacy-data removal; equipment mapping pending.

## Decision

The user explicitly rejected keeping any legacy history or a manual conversion
workflow, then confirmed: permanently delete legacy workouts, sessions, records
and drafts, retaining settings and the new library. This supersedes the
preservation requirement in ADR 0001 and the earlier M1 library report.

Room schema 4 copies the old preferences object into `app_settings`, then drops
`journal_snapshot`, in the migration transaction. Migration paths from versions
1 and 2 run through 3 before this reset. Fresh installs never create a legacy
snapshot or seed development samples. Library tables and their import marker
are not modified. Subsequent starts do not repeat the reset.

The old JSON repository, generic actuals forms, editor, history, timer and backup
screens/adapters are removed from Android. Their obsolete implementation tests
are retired with that code, not counted as passing new-app regressions. The new
entry point uses only the Room-backed library and settings ViewModel.

Malformed stored JSON fails visibly and rolls back rather than silently losing
settings. This is a logical deletion of app-managed data, not a secure-erasure
guarantee for SQLite free pages or flash storage. Previously exported backups
outside the app are not erased or re-imported.

## Delivery boundary

The replacement typed logging, timer, profile, custom builder, history, share
and PR features remain open. No legacy compatibility screen or misleading
Start/Log/Share button is exposed as a substitute. The current library slice
alone does not satisfy the full Logging v2 specification.

## Equipment proposal

The user chose to review a separate movement-to-equipment proposal before use.
`docs/data/equipment-mapping.proposed.json` covers each of the 66 source movement
keys exactly once and does not change the supplied seed or APK assets.
Alternatives require review, especially unspecified muscle-up/back-extension
variants, wall-supported HSPU, jumping pull-up setup and farmer's carry
apparatus. Apparatus matching must not silently redefine Rx or PR equivalence.
