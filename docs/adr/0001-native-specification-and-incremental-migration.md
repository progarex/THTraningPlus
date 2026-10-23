# 0001: Native specification and incremental migration

## Context

The new Android specification conflicts with the historical README: Room/Hilt
versus a single SQLite module, an Azure API contract versus Supabase, and
version-based last-write-wins with session conflict copies versus manual conflict
selection. Existing workouts, sessions, drafts, backups and IDs must remain usable.

## Decision

The user confirmed that the attached Android specification is authoritative.
Migrate the existing Android application in place, preserving its application ID
and private database. Work milestone by milestone, never starting the next before
the current gate passes. The legacy admin, Flutter and backend trees are retained
but are not new Android dependencies or deliverables.

M0 introduces infrastructure only. It does not reinterpret scoring, automatically
link accounts, upload personal data, or implement conflict resolution. Clarify
ambiguous comparison and version rules before their milestones.

## Alternatives

- Replace the app: rejected because it risks data and feature loss.
- Keep the historical specification authoritative: rejected by the user.
- Build a second Android app: rejected by the user.
