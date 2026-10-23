# 0007: Logging v2 contract and delivery gate

## Context

The user supplied the Logging v2 specification, replacing the earlier score
model and logging UX, but not the timer engine. The user also supplied a JSON
library through the clarification form. Its schema version is 1 and it contains
135 workouts and 66 localized movements. The source JSON has been preserved
unchanged in the session deliverables; it has not yet been imported into app
storage or substituted with generated workouts.

## Decision

The user explicitly selected:

- Finish outstanding M0 checks before implementing Logging v2 within M1-M3.
- DISTANCE_TIME stores distance, time and pace, but awards no automatic PR until
  standard-distance comparison rules are specified.
- LOAD_SETS compares the highest completed prescribed-rep set load. Total volume
  is informational and does not break ties.

Preserve existing sessions, workouts, IDs and backup compatibility during the
future migration. Each scored block will use its declared score type, with
optional movement detail rather than a generic required actuals form. These are
accepted requirements, not a claim that the new model or UI is implemented.

## Current gate evidence

The missing API 26 test image was installed and the current app passed 20
instrumentation tests plus 5 Room migration/preservation tests on Android 8.0.
Hosted CI verification remains blocked: the MCP workflow lookup failed with a
missing-header error and the public REST fallback returned HTTP 404. No
credentials were requested, commits pushed, or CI success inferred.

The user subsequently explicitly deferred hosted CI and authorized proceeding
with Logging v2 on the passing local checks. This is a gate exception, not a
claim that hosted CI passed. The M1 library/domain slice may now proceed, while
retaining milestone validation before the new logging and PR slices.

## Alternatives

- Rank DISTANCE_TIME by raw pace across arbitrary distances: rejected because
  the user selected no automatic PR.
- Use volume as a LOAD_SETS tie-breaker: rejected by the selected rule.
- Start the new logging slice while M0 remains open: not authorized by the
  user's selected milestone order.
