# Offline session DTO compatibility

There is no deployed session endpoint or Azure Functions API in this checkout.
This document defines additive local/export compatibility, not a server release.

`TrainingResult` is the frozen source of truth. Existing fields are unchanged;
the following optional fields default to null for older payloads:

| Field | Type | Meaning |
| --- | --- | --- |
| `startedAt` | integer or null | Recorded start, Unix epoch milliseconds |
| `endedAt` | integer or null | Recorded end, Unix epoch milliseconds |
| `zoneId` | string or null | IANA zone captured when recording started |

For results without `startedAt`, `date` remains the selected ISO local date.
When explicit `startedAt` exists, the indexed date is its local date in the
frozen zone, even if the payload date is inconsistent. Never derive a legacy session date
from `savedAt`, which is the save timestamp, not the activity timestamp. New GPS
sessions should set `date` to the start instant in the captured zone; manual
backdating must remain intact. Unknown start/end, moving time and elevation are
not fabricated. A missing zone uses the device zone once during backfill and is
then retained in the Room index. New live tracks capture nullable `zoneId` at
start and nullable `endedAt` at finish; these columns are additive in schema 7.
`LogDraft` carries the same nullable `startedAt`, `endedAt`, `zoneId` fields
through GPS-to-log navigation, defaulting to null for existing drafts.
Track points add nullable `altitudeM` (metres); existing points remain null, not
zero. New fixes store altitude only when altitude and vertical accuracy are
available, vertical accuracy is at most 20 metres, and altitude is finite.
Missing historical elevation is never inferred from coordinates or fabricated.

Room schema 7 adds `localDate`, `zoneId`, `startedAt`, `endedAt`, `durationSec`,
`distanceM`, `prCount`, `workoutId`, `metadataDerived`, and a local-date index.
Null duration means unavailable, not zero; `missingTime` in SQL aggregates
counts those sessions. Distance is actual scored work, or GPS distance replacing
the scored total (never added twice). Partial distance without an explicit
rep-to-distance prescription is excluded rather than guessed.
Textually modified prescriptions also exclude inferred prescription distance;
explicit distance scores and GPS distances remain usable.
Historical PR counts use `ScoreRules.isPr`, including its conservative comparison boundaries.
`session_sports` materializes performed distance by frozen movement key; its SQL
aggregate is exposed by `DashboardDao.sports(start, end)`. GPS replaces the one
marked `autoFillFromGps` block; other blocks retain their actual scored distance.
Multiple marked GPS blocks are replaced together by one `mixed` GPS distance,
while explicitly non-GPS blocks remain additive. If no block is marked in a
multi-block legacy workout, attribution is ambiguous: only the GPS total is
counted as `mixed`, avoiding possible double counting. Single-block attribution
uses its movement when unambiguous. Sport distances sum to the session distance.
Latest-session order is end timestamp, falling back to save timestamp. Day
results are ordered by start timestamp ascending, falling back to save timestamp.

## Writer / reader contract

1. Open/migrate the database off the main thread.
2. Call `SessionIndex.rebuild(database)` before exposing dashboard data. Schema
   migration populates selected dates, but numeric facts are not ready until
   this startup gate completes successfully. Surface errors; do not display
   unbackfilled zeros as validated statistics.
3. Call `SessionBackfill.enqueue(context)` to schedule the unique, persistent
   verification/backfill job. It uses the default `journal.db` name.
4. Within each insert/delete transaction, call `SessionIndex.rebuild(database)`.
   It opens a nested Room transaction safely, and backdated changes recompute
   historical PR flags. Decode/validation failures abort the complete transaction;
   no row is silently skipped. Worker retries transient SQLite failures, reports
   malformed records as failed work, and never deletes their payloads.
5. Read dashboard totals using `DashboardDao` SQL Flows. Period bounds are
   inclusive ISO dates; `WeeklyStatsUseCase` uses the full device locale for
   week boundaries and matches elapsed weekdays in the preceding week.

The rebuild is idempotent and atomic: interruption leaves either all old facts
or all new facts. Restarting the unique job safely recomputes the same index.
Future network serializers must tolerate absent optional fields. No remote
backfill or server availability is required for local operation.
